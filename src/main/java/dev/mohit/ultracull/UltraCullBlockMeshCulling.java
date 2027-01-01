package dev.mohit.ultracull;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.BlockRenderView;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Experimental per-block mesh suppression for Sodium 0.1.0 and 0.2.0.
 * Runs only while Sodium is rebuilding a section mesh. It never mutates world
 * data. Hidden models are omitted from that camera-specific mesh and affected
 * sections are scheduled for rebuild when the camera view bucket changes.
 */
public final class UltraCullBlockMeshCulling {
    private static final int MAX_DDA_STEPS = 64;
    private static final int MAX_TRACKED_CULLED_SECTIONS = 4096;
    private static final int MAX_REBUILDS_PER_FRAME = 4;
    private static final double[] SAMPLE_COORDS = {0.08D, 0.29D, 0.50D, 0.71D, 0.92D};
    private static final int[] FAST_U = {2, 0, 4, 0, 4};
    private static final int[] FAST_V = {2, 0, 0, 4, 4};
    private static final int[] BALANCED_U = {0, 2, 4, 0, 2, 4, 0, 2, 4};
    private static final int[] BALANCED_V = {0, 0, 0, 2, 2, 2, 4, 4, 4};
    private static final int[] PRECISE_U = {
            0, 1, 2, 3, 4,
            0, 1, 2, 3, 4,
            0, 1, 2, 3, 4,
            0, 1, 2, 3, 4,
            0, 1, 2, 3, 4
    };
    private static final int[] PRECISE_V = {
            0, 0, 0, 0, 0,
            1, 1, 1, 1, 1,
            2, 2, 2, 2, 2,
            3, 3, 3, 3, 3,
            4, 4, 4, 4, 4
    };

    private static volatile boolean enabled;
    private static volatile CameraSnapshot cameraSnapshot;
    // Primitive bucket state avoids allocating a CameraBucket on every renderer update.
    private static int lastBucketX;
    private static int lastBucketY;
    private static int lastBucketZ;
    private static boolean lastBucketValid;
    private static volatile boolean forceRefresh;
    private static volatile long cameraGeneration;

    private static final ThreadLocal<BuildState> BUILD = new ThreadLocal<>();
    private static final ConcurrentMap<SectionKey, Boolean> CULLED_SECTIONS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<SectionKey> PENDING_REBUILDS = new ConcurrentLinkedQueue<>();
    private static final Set<SectionKey> PENDING_REBUILD_SET = ConcurrentHashMap.newKeySet();

    private static final AtomicLong totalBlocksTested = new AtomicLong();
    private static final AtomicLong totalBlocksSkipped = new AtomicLong();
    private static final AtomicLong totalRaysCast = new AtomicLong();
    private static final AtomicLong budgetFallbacks = new AtomicLong();

    private static volatile Method scheduleRebuildMethod;
    private static volatile Class<?> scheduleRebuildClass;

    private UltraCullBlockMeshCulling() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        if (enabled != value) {
            enabled = value;
            forceRefresh = true;
        }
    }

    public static void beginFrame(Camera camera) {
        if (camera == null) {
            cameraSnapshot = null;
            return;
        }

        // The default/off path needs no camera snapshot. Keep one only while
        // culling is active or previously omitted meshes still need restoring.
        if (!enabled && !forceRefresh
                && CULLED_SECTIONS.isEmpty() && PENDING_REBUILDS.isEmpty()) {
            cameraSnapshot = null;
            return;
        }

        Vec3d pos = camera.getPos();
        cameraSnapshot = new CameraSnapshot(pos.x, pos.y, pos.z);
    }

    /** Called on Sodium's worker thread at the start of each section mesh build. */
    public static void beginBuild() {
        // Avoid allocating thread-local build state on every Sodium mesh build
        // while the experimental feature is disabled (the normal/default path).
        if (!enabled) {
            BUILD.remove();
            return;
        }
        int rayBudget;
        long maxBuildNanos;
        UltraCullCullingEngine.Quality quality = UltraCullCullingEngine.getQuality();
        if (quality == UltraCullCullingEngine.Quality.FAST) {
            rayBudget = 96;
            maxBuildNanos = 100_000L;
        } else if (quality == UltraCullCullingEngine.Quality.PRECISE) {
            rayBudget = 192;
            maxBuildNanos = 250_000L;
        } else {
            rayBudget = 128;
            maxBuildNanos = 160_000L;
        }

        // Capture one camera/quality snapshot per section build.
        BuildState previous = BUILD.get();
        if (previous != null) {
            publishStats(previous);
        }
        BUILD.set(new BuildState(rayBudget, maxBuildNanos, quality, cameraSnapshot, cameraGeneration));
    }

    /** Always called at the end of a mesh build to release its thread-local snapshot. */
    public static void endBuild() {
        BuildState build = BUILD.get();
        if (build != null) {
            publishStats(build);
        }
        BUILD.remove();
    }

    private static void publishStats(BuildState build) {
        totalBlocksTested.addAndGet(build.blocksTested);
        totalBlocksSkipped.addAndGet(build.blocksSkipped);
        totalRaysCast.addAndGet(build.raysCast);
        budgetFallbacks.addAndGet(build.budgetFallbacks);
    }

    /** A world/block change can invalidate the opaque paths used by old meshes. */
    public static void invalidateVisibility() {
        // Ordinary block changes cannot affect a feature that is idle and has
        // no omitted meshes waiting to be restored.
        if (enabled || !CULLED_SECTIONS.isEmpty() || !PENDING_REBUILDS.isEmpty()) {
            forceRefresh = true;
        }
    }

    /**
     * Injected at the head of Sodium BlockRenderer.renderModel(). Returning true
     * causes Sodium to omit this block's model geometry from the section mesh.
     */
    public static boolean shouldSkipBlock(BlockRenderView world, BlockState state, BlockPos pos) {
        if (!enabled || world == null || state == null || pos == null) {
            return false;
        }

        BuildState build = BUILD.get();
        CameraSnapshot camera = build == null ? null : build.camera;
        if (build == null || camera == null || build.generation != cameraGeneration) {
            return false;
        }

        // Restrict this experimental path to full opaque cubes. Complex models,
        // transparent blocks, fluids, and block entities stay on Sodium's path.
        if (!state.isOpaqueFullCube(world, pos)
                || state.getBlock().hasBlockEntity()
                || !state.getFluidState().isEmpty()) {
            return false;
        }
        // Modded blocks can report an opaque cube while using custom/non-cube
        // model geometry. This first mesh-suppression release only removes
        // vanilla full-cube models; unknown namespaces always fail open.
        if (!build.access.isVanillaBlock(state.getBlock())) {
            return false;
        }

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        double cx = x + 0.5D;
        double cy = y + 0.5D;
        double cz = z + 0.5D;

        // Close blocks are intentionally left alone: a small camera movement
        // can expose their edges, and the GPU cost is usually small.
        if (Math.abs(camera.x - cx) > 16.0D
                || Math.abs(camera.y - cy) > 16.0D
                || Math.abs(camera.z - cz) > 16.0D) {
            return false;
        }

        if (!build.prepareView(world, camera, x, y, z)) {
            return false;
        }

        build.blocksTested++;
        boolean occluded = testCameraFacingFaces(build, camera, x, y, z);
        if (occluded && build.generation == cameraGeneration) {
            if (!build.sectionRecorded) {
                SectionKey section = new SectionKey(x >> 4, y >> 4, z >> 4);
                // Never omit geometry unless there is room to track its restoration.
                if (!CULLED_SECTIONS.containsKey(section)
                        && CULLED_SECTIONS.size() >= MAX_TRACKED_CULLED_SECTIONS) {
                    build.budgetFallbacks++;
                    return false;
                }
                CULLED_SECTIONS.put(section, Boolean.TRUE);
                build.sectionRecorded = true;
            }
            build.blocksSkipped++;
            return true;
        }
        return false;
    }

    private static boolean testCameraFacingFaces(BuildState build, CameraSnapshot camera,
                                                   int x, int y, int z) {
        int[] sampleU;
        int[] sampleV;
        int sampleCount;
        UltraCullCullingEngine.Quality quality = build.quality;
        if (quality == UltraCullCullingEngine.Quality.FAST) {
            sampleU = FAST_U;
            sampleV = FAST_V;
            sampleCount = FAST_U.length;
        } else if (quality == UltraCullCullingEngine.Quality.PRECISE) {
            sampleU = PRECISE_U;
            sampleV = PRECISE_V;
            sampleCount = PRECISE_U.length;
        } else {
            sampleU = BALANCED_U;
            sampleV = BALANCED_V;
            sampleCount = BALANCED_U.length;
        }

        boolean sampledFace = false;
        double[] coords = SAMPLE_COORDS;

        if (camera.x < x) {
            sampledFace = true;
            if (!testFace(build, camera, x, y, z, 0,
                    x + 0.015D, sampleU, sampleV, sampleCount, coords)) return false;
        } else if (camera.x > x + 1.0D) {
            sampledFace = true;
            if (!testFace(build, camera, x, y, z, 0,
                    x + 0.985D, sampleU, sampleV, sampleCount, coords)) return false;
        }

        if (camera.y < y) {
            sampledFace = true;
            if (!testFace(build, camera, x, y, z, 1,
                    y + 0.015D, sampleU, sampleV, sampleCount, coords)) return false;
        } else if (camera.y > y + 1.0D) {
            sampledFace = true;
            if (!testFace(build, camera, x, y, z, 1,
                    y + 0.985D, sampleU, sampleV, sampleCount, coords)) return false;
        }

        if (camera.z < z) {
            sampledFace = true;
            if (!testFace(build, camera, x, y, z, 2,
                    z + 0.015D, sampleU, sampleV, sampleCount, coords)) return false;
        } else if (camera.z > z + 1.0D) {
            sampledFace = true;
            if (!testFace(build, camera, x, y, z, 2,
                    z + 0.985D, sampleU, sampleV, sampleCount, coords)) return false;
        }

        return sampledFace;
    }

    private static boolean testFace(BuildState build, CameraSnapshot camera,
                                    int blockX, int blockY, int blockZ,
                                    int axis, double faceCoordinate,
                                    int[] sampleU, int[] sampleV, int sampleCount,
                                    double[] coords) {
        for (int i = 0; i < sampleCount; i++) {
            // Hard per-build CPU budget: stop optional occlusion work before it
            // can steal an unbounded slice of Sodium's mesh-worker time.
            if (System.nanoTime() - build.startedNanos >= build.maxBuildNanos) {
                build.budgetFallbacks++;
                return false;
            }
            if (build.raysUsed >= build.rayBudget) {
                build.budgetFallbacks++;
                return false;
            }

            double u = coords[sampleU[i]];
            double v = coords[sampleV[i]];
            double endX;
            double endY;
            double endZ;
            if (axis == 0) {
                endX = faceCoordinate;
                endY = blockY + u;
                endZ = blockZ + v;
            } else if (axis == 1) {
                endX = blockX + u;
                endY = faceCoordinate;
                endZ = blockZ + v;
            } else {
                endX = blockX + u;
                endY = blockY + v;
                endZ = faceCoordinate;
            }

            build.raysUsed++;
            build.raysCast++;
            if (!VoxelRayTracer.isBlocked(camera.x, camera.y, camera.z,
                    endX, endY, endZ, blockX, blockY, blockZ,
                    MAX_DDA_STEPS, build.access)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Called at the tail of Sodium updateGraph (0.1.0) / update (0.2.0).
     * Camera buckets trigger bounded mesh rebuilds; previously culled sections
     * are also rebuilt so omitted geometry can be restored when the view changes.
     */
    public static void onManagerUpdated(Object manager, Camera camera) {
        CameraSnapshot snapshot = cameraSnapshot;
        if (manager == null || snapshot == null) return;
        // With block-mesh culling off, do no camera-bucket work or rebuild scheduling
        // unless a toggle/world change left restoration work pending.
        if (!enabled && !forceRefresh && PENDING_REBUILDS.isEmpty()) return;

        int bucketX = (int) Math.floor(snapshot.x);
        int bucketY = (int) Math.floor(snapshot.y);
        int bucketZ = (int) Math.floor(snapshot.z);
        boolean bucketChanged = !lastBucketValid
                || bucketX != lastBucketX || bucketY != lastBucketY || bucketZ != lastBucketZ;
        boolean mustRefresh = forceRefresh || (enabled && bucketChanged);
        lastBucketX = bucketX;
        lastBucketY = bucketY;
        lastBucketZ = bucketZ;
        lastBucketValid = true;

        if (mustRefresh) {
            cameraGeneration++;
            forceRefresh = false;

            for (SectionKey section : CULLED_SECTIONS.keySet()) {
                enqueueRebuild(section);
            }

            // Rebuild nearby meshes only while enabling the experimental feature.
            // Disabling it only restores sections that actually had culled geometry.
            if (enabled) {
                int centerX = floorToSection(snapshot.x);
                int centerY = floorToSection(snapshot.y);
                int centerZ = floorToSection(snapshot.z);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int sectionY = centerY + dy;
                            if (sectionY >= 0 && sectionY <= 15) {
                                enqueueRebuild(new SectionKey(centerX + dx, sectionY, centerZ + dz));
                            }
                        }
                    }
                }
            }
        }

        if (PENDING_REBUILDS.isEmpty()) return;
        try {
            Method scheduler = getScheduleRebuild(manager.getClass());
            int rebuilt = 0;
            while (rebuilt < MAX_REBUILDS_PER_FRAME) {
                SectionKey section = PENDING_REBUILDS.poll();
                if (section == null) break;
                try {
                    scheduler.invoke(manager, section.x, section.y, section.z, Boolean.FALSE);
                    CULLED_SECTIONS.remove(section);
                    PENDING_REBUILD_SET.remove(section);
                    rebuilt++;
                } catch (Throwable schedulingFailure) {
                    // Retain the pending marker and queue item for a later retry.
                    PENDING_REBUILDS.offer(section);
                    enabled = false;
                    forceRefresh = false;
                    return;
                }
            }
        } catch (Throwable incompatibleManager) {
            enabled = false;
            forceRefresh = true;
        }
    }

    private static void enqueueRebuild(SectionKey section) {
        if (section != null && PENDING_REBUILD_SET.add(section)) {
            PENDING_REBUILDS.offer(section);
        }
    }

    private static synchronized Method getScheduleRebuild(Class<?> managerClass) throws NoSuchMethodException {
        if (scheduleRebuildMethod == null || scheduleRebuildClass != managerClass) {
            scheduleRebuildMethod = managerClass.getMethod("scheduleRebuild",
                    int.class, int.class, int.class, boolean.class);
            scheduleRebuildClass = managerClass;
        }
        return scheduleRebuildMethod;
    }

    public static long getBlocksTested() { return totalBlocksTested.get(); }
    public static long getBlocksSkipped() { return totalBlocksSkipped.get(); }
    public static long getRaysCast() { return totalRaysCast.get(); }
    public static long getBudgetFallbacks() { return budgetFallbacks.get(); }
    public static int getPendingRestoreSections() { return CULLED_SECTIONS.size(); }
    public static int getPendingRebuilds() { return PENDING_REBUILDS.size(); }
    public static int getTrackedCulledSections() { return CULLED_SECTIONS.size(); }

    private static int floorToSection(double coordinate) {
        return ((int) Math.floor(coordinate)) >> 4;
    }

    private static final class BuildState {
        final int rayBudget;
        final long maxBuildNanos;
        final long startedNanos = System.nanoTime();
        final UltraCullCullingEngine.Quality quality;
        final CameraSnapshot camera;
        final long generation;
        final WorldAdapter access = new WorldAdapter();
        int raysUsed;
        long blocksTested;
        long blocksSkipped;
        long raysCast;
        long budgetFallbacks;
        Object currentView;
        boolean boundsValid;
        boolean cameraVoxelClear;
        boolean sectionRecorded;
        int minX, minY, minZ, maxX, maxY, maxZ;

        BuildState(int rayBudget, long maxBuildNanos, UltraCullCullingEngine.Quality quality,
                   CameraSnapshot camera, long generation) {
            this.rayBudget = rayBudget;
            this.maxBuildNanos = maxBuildNanos;
            this.quality = quality;
            this.camera = camera;
            this.generation = generation;
        }

        boolean prepareView(BlockRenderView view, CameraSnapshot camera, int x, int y, int z) {
            if (currentView != view) {
                currentView = view;
                boundsValid = resolveBounds(view);
                access.view = view;
                cameraVoxelClear = false;
                if (boundsValid) {
                    int cameraX = (int) Math.floor(camera.x);
                    int cameraY = (int) Math.floor(camera.y);
                    int cameraZ = (int) Math.floor(camera.z);
                    if (cameraX >= minX && cameraX < maxX
                            && cameraY >= minY && cameraY < maxY
                            && cameraZ >= minZ && cameraZ < maxZ) {
                        // If the eye voxel is opaque, fail open for the whole slice.
                        cameraVoxelClear = !access.isOpaqueFullCube(cameraX, cameraY, cameraZ);
                    }
                }
            }
            // Both endpoints must lie inside the copied WorldSlice. A missing
            // part of the ray is never interpreted as empty space or a blocker.
            return boundsValid && cameraVoxelClear
                    && x >= minX && x < maxX
                    && y >= minY && y < maxY
                    && z >= minZ && z < maxZ;
        }

        private boolean resolveBounds(BlockRenderView view) {
            try {
                Class<?> type = view.getClass();
                // Sodium 0.1.0: an 18³ WorldSlice, exposed by block offsets.
                try {
                    Method ox = type.getMethod("getBlockOffsetX");
                    Method oy = type.getMethod("getBlockOffsetY");
                    Method oz = type.getMethod("getBlockOffsetZ");
                    minX = ((Number) ox.invoke(view)).intValue();
                    minY = ((Number) oy.invoke(view)).intValue();
                    minZ = ((Number) oz.invoke(view)).intValue();
                    maxX = minX + 18;
                    maxY = minY + 18;
                    maxZ = minZ + 18;
                    return true;
                } catch (NoSuchMethodException ignored) {
                    // Continue with the 0.2.0 layout.
                }

                // Sodium 0.2.0: a 3×3×3 section snapshot around the target.
                Method getOrigin = type.getMethod("getOrigin");
                Object origin = getOrigin.invoke(view);
                Class<?> originType = origin.getClass();
                int sectionX = ((Number) originType.getMethod("getX").invoke(origin)).intValue();
                int sectionY = ((Number) originType.getMethod("getY").invoke(origin)).intValue();
                int sectionZ = ((Number) originType.getMethod("getZ").invoke(origin)).intValue();
                minX = (sectionX - 1) << 4;
                minY = (sectionY - 1) << 4;
                minZ = (sectionZ - 1) << 4;
                maxX = minX + 48;
                maxY = minY + 48;
                maxZ = minZ + 48;
                return true;
            } catch (Throwable unknownSliceLayout) {
                return false;
            }
        }
    }

    private static final class WorldAdapter implements VoxelRayTracer.OcclusionView {
        BlockRenderView view;
        final BlockPos.Mutable pos = new BlockPos.Mutable();
        final Map<Block, Boolean> vanillaBlockCache = new IdentityHashMap<>();

        boolean isVanillaBlock(Block block) {
            Boolean cached = vanillaBlockCache.get(block);
            if (cached != null) return cached.booleanValue();
            net.minecraft.util.Identifier blockId = Registry.BLOCK.getId(block);
            boolean vanilla = blockId != null && "minecraft".equals(blockId.getNamespace());
            vanillaBlockCache.put(block, Boolean.valueOf(vanilla));
            return vanilla;
        }

        @Override
        public boolean isOpaqueFullCube(int x, int y, int z) {
            pos.set(x, y, z);
            BlockState state = view.getBlockState(pos);
            return state != null && state.isOpaqueFullCube(view, pos)
                    && isVanillaBlock(state.getBlock());
        }
    }

    private static final class CameraSnapshot {
        final double x, y, z;

        CameraSnapshot(double x, double y, double z) {
            this.x = x; this.y = y; this.z = z;
        }
    }

    private static final class SectionKey {
        final int x, y, z;
        SectionKey(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        @Override public boolean equals(Object obj) {
            if (!(obj instanceof SectionKey)) return false;
            SectionKey other = (SectionKey) obj;
            return x == other.x && y == other.y && z == other.z;
        }
        @Override public int hashCode() { return ((x * 31) + y) * 31 + z; }
    }
}
