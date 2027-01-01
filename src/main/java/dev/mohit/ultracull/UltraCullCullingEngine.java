package dev.mohit.ultracull;

import dev.mohit.ultracull.math.BoundingBoxMath;
import dev.mohit.ultracull.math.DistanceMath;
import dev.mohit.ultracull.math.VectorMath;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.lang.reflect.Method;
/**
 * Client-side, section-level occlusion culling for Sodium 0.1.0 and 0.2.0.
 *
 * The section render list is shared between all block render passes. This class
 * therefore rejects an entire 16x16x16 section only after rays to its expanded
 * camera-facing bounds are blocked by opaque full-cube blocks. It never changes
 * world data, block states, collision, or chunk meshes.
 *
 * The ray grid is a heuristic, not a mathematical proof of occlusion. The
 * conservative margins, full-cube-only occluders, fail-open behavior, and
 * explicit quality profiles reduce (but cannot eliminate) false positives.
 */
public final class UltraCullCullingEngine {
    public enum Quality {
        FAST("Fast", 3, 24, 72.0D, 0.75D, 120_000L),
        BALANCED("Balanced", 3, 48, 88.0D, 0.85D, 200_000L),
        PRECISE("Precise", 5, 80, 104.0D, 1.00D, 350_000L);

        public final String label;
        public final int grid;
        public final int rayBudget;
        public final double maxDistance;
        public final double margin;
        public final long maxNanos;

        Quality(String label, int grid, int rayBudget, double maxDistance, double margin, long maxNanos) {
            this.label = label;
            this.grid = grid;
            this.rayBudget = rayBudget;
            this.maxDistance = maxDistance;
            this.margin = margin;
            this.maxNanos = maxNanos;
        }

        public Quality next() {
            Quality[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    private static final double MIN_CULL_DISTANCE_SQUARED = 24.0D * 24.0D;
    private static final int MAX_CACHE_ENTRIES = 8192;
    private static final double CAMERA_POSITION_EPSILON = 0.035D;
    private static final int MAX_SECTION_RAY_STEPS = 128;
    private static final SectionRayAccess SECTION_RAY_ACCESS = new SectionRayAccess();
        // Opt-in: Sodium already performs frustum/face culling; extra occlusion work must prove useful first.
    private static volatile boolean enabled = false;
    private static volatile Quality quality = Quality.FAST;
    private static Camera camera;
    private static Vec3d cameraPos;
    private static double previousX;
    private static double previousY;
    private static double previousZ;
        private static World previousWorld;
    private static boolean cameraMovedThisFrame;
    private static boolean cameraVoxelClear;

    private static int raycastsThisFrame;
    private static int sectionsConsideredThisFrame;
    private static int sectionsTestedThisFrame;
    private static int sectionsCulledThisFrame;
    private static int sectionsSkippedByBudgetThisFrame;
    private static int sectionsSkippedByTimeBudgetThisFrame;
    private static int cacheHitsThisFrame;
    private static int cacheMissesThisFrame;
    private static long cullingStartNanos;
    private static boolean currentTestBudgetAborted;
    // Primitive direct-mapped cache avoids boxing and linked-node allocation in the render path.
    private static final PrimitiveVisibilityCache visibilityCache =
            new PrimitiveVisibilityCache(MAX_CACHE_ENTRIES);

    private static Method getChunkX;
    private static Method getChunkY;
    private static Method getChunkZ;
    private static Method isTickable;
    private static Method getData;
    private static Method getBlockEntities;
    private static Method getGlobalBlockEntities;

    private UltraCullCullingEngine() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
        visibilityCache.clear();
    }

    public static Quality getQuality() {
        return quality;
    }

    public static Quality cycleQuality() {
        quality = quality.next();
        visibilityCache.clear();
        return quality;
    }

    public static void invalidateVisibilityCache() {
        // Block updates are common; an inactive, empty cache has nothing to invalidate.
        if (enabled && visibilityCache.size() != 0) {
            visibilityCache.clear();
        }
    }

    public static int getRaycastsThisFrame() {
        return raycastsThisFrame;
    }

    public static int getSectionsConsideredThisFrame() {
        return sectionsConsideredThisFrame;
    }

    public static int getSectionsTestedThisFrame() {
        return sectionsTestedThisFrame;
    }

    public static int getSectionsCulledThisFrame() {
        return sectionsCulledThisFrame;
    }

    public static int getSectionsSkippedByBudgetThisFrame() { return sectionsSkippedByBudgetThisFrame; }
    public static int getSectionsSkippedByTimeBudgetThisFrame() { return sectionsSkippedByTimeBudgetThisFrame; }
    public static int getCacheHitsThisFrame() { return cacheHitsThisFrame; }
    public static int getCacheMissesThisFrame() { return cacheMissesThisFrame; }
    public static double getFrameBudgetMillis() { return quality.maxNanos / 1_000_000.0D; }

    public static int getCacheSize() { return visibilityCache.size(); }
    public static int getCacheCapacity() { return visibilityCache.capacity(); }

    public static boolean didCameraMoveThisFrame() {
        return cameraMovedThisFrame;
    }

    public static void beginFrame(Camera activeCamera) {
        camera = activeCamera;
        cameraPos = activeCamera == null ? null : activeCamera.getPos();
        cullingStartNanos = 0L;
        raycastsThisFrame = 0;
        sectionsConsideredThisFrame = 0;
        sectionsTestedThisFrame = 0;
        sectionsCulledThisFrame = 0;
        sectionsSkippedByBudgetThisFrame = 0;
        sectionsSkippedByTimeBudgetThisFrame = 0;
        cacheHitsThisFrame = 0;
        cacheMissesThisFrame = 0;
        MinecraftClient client = MinecraftClient.getInstance();
        World world = client.world;
        if (world == null || cameraPos == null) {
            if (enabled && visibilityCache.size() != 0) {
                visibilityCache.clear();
            }
            cameraMovedThisFrame = true;
            cameraVoxelClear = false;
            SECTION_RAY_ACCESS.setWorld(null);
            previousWorld = world;
            return;
        }

        if (enabled) {
            SECTION_RAY_ACCESS.setWorld(world);
            cameraVoxelClear = SECTION_RAY_ACCESS.isCameraVoxelClear(
                    cameraPos.x, cameraPos.y, cameraPos.z);
        } else {
            // Keep the default/off path free of the added block-state lookup.
            SECTION_RAY_ACCESS.setWorld(null);
            cameraVoxelClear = false;
        }

        // Occlusion from a fixed camera position is independent of camera yaw/pitch.
        // Do not throw away the cache just because the player looks around.
        boolean cameraMoved = Math.abs(cameraPos.x - previousX) > CAMERA_POSITION_EPSILON
                || Math.abs(cameraPos.y - previousY) > CAMERA_POSITION_EPSILON
                || Math.abs(cameraPos.z - previousZ) > CAMERA_POSITION_EPSILON;

        cameraMovedThisFrame = world != previousWorld || cameraMoved;
        if (enabled && cameraMovedThisFrame && visibilityCache.size() != 0) {
            // Cached occlusion is view-dependent. Never reuse it after a view change.
            visibilityCache.clear();
        }

        previousWorld = world;
        previousX = cameraPos.x;
        previousY = cameraPos.y;
        previousZ = cameraPos.z;
            }

    public static boolean shouldCull(Object sodiumRenderSection) {
        if (!enabled || camera == null || cameraPos == null || sodiumRenderSection == null) {
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        World world = client.world;
        if (world == null || client.player == null || !cameraVoxelClear) {
            return false;
        }

        sectionsConsideredThisFrame++;

        int chunkX;
        int chunkY;
        int chunkZ;
        try {
            ensureAccessors(sodiumRenderSection.getClass());
            chunkX = ((Number) getChunkX.invoke(sodiumRenderSection)).intValue();
            chunkY = ((Number) getChunkY.invoke(sodiumRenderSection)).intValue();
            chunkZ = ((Number) getChunkZ.invoke(sodiumRenderSection)).intValue();

            // Animated textures must retain Sodium's normal sprite-ticking path.
            if (((Boolean) isTickable.invoke(sodiumRenderSection)).booleanValue()) {
                return false;
            }

            // Block entities may render outside their owning block's cube.
            Object sectionData = getData.invoke(sodiumRenderSection);
            if (sectionData == null) {
                return false;
            }
            Object blockEntities = getBlockEntities.invoke(sectionData);
            if (isNonEmptyCollection(blockEntities)) {
                return false;
            }
            Object globalBlockEntities = getGlobalBlockEntities.invoke(sectionData);
            if (isNonEmptyCollection(globalBlockEntities)) {
                return false;
            }
        } catch (Throwable error) {
            // Fail open on every reflection/API mismatch.
            return false;
        }

        int minX = chunkX << 4;
        int minY = chunkY << 4;
        int minZ = chunkZ << 4;
        int maxX = minX + 16;
        int maxY = minY + 16;
        int maxZ = minZ + 16;

        // Never cull the section containing the camera.
        if (cameraPos.x >= minX && cameraPos.x <= maxX
                && cameraPos.y >= minY && cameraPos.y <= maxY
                && cameraPos.z >= minZ && cameraPos.z <= maxZ) {
            return false;
        }

        double dx = minX + 8.0D - cameraPos.x;
        double dy = minY + 8.0D - cameraPos.y;
        double dz = minZ + 8.0D - cameraPos.z;
        double distanceSquared = DistanceMath.euclideanSq(dx, dy, dz);
        if (distanceSquared < MIN_CULL_DISTANCE_SQUARED) {
            return false;
        }
        double nearestDistanceSquared = BoundingBoxMath.pointDistanceSquared(
                cameraPos.x, cameraPos.y, cameraPos.z,
                minX, minY, minZ, maxX, maxY, maxZ);
        if (nearestDistanceSquared > quality.maxDistance * quality.maxDistance) {
            return false;
        }

        long key = packSectionPos(chunkX, chunkY, chunkZ);
        byte cached = visibilityCache.get(key);
        if (cached != 0) {
            cacheHitsThisFrame++;
            if (cached == 1) {
                sectionsCulledThisFrame++;
                return true;
            }
            return false;
        }
        cacheMissesThisFrame++;

        long now = System.nanoTime();
        if (cullingStartNanos == 0L) {
            cullingStartNanos = now;
        } else if (now - cullingStartNanos >= quality.maxNanos) {
            sectionsSkippedByTimeBudgetThisFrame++;
            return false;
        }

        int expectedRays = estimateRayCount(minX, minY, minZ, maxX, maxY, maxZ, quality.grid,
                quality.margin);
        if (expectedRays <= 0) {
            return false;
        }
        if (raycastsThisFrame + expectedRays > quality.rayBudget) {
            sectionsSkippedByBudgetThisFrame++;
            return false;
        }

        sectionsTestedThisFrame++;
        currentTestBudgetAborted = false;
        boolean occluded = isEntireSectionOccluded(world, minX, minY, minZ,
                maxX, maxY, maxZ, quality.grid, quality.margin);
        // A time-budget abort is not a visibility result; do not cache it.
        if (!currentTestBudgetAborted) {
            visibilityCache.put(key, (byte) (occluded ? 1 : 2));
        }
        if (occluded) {
            sectionsCulledThisFrame++;
        }
        return occluded;
    }

    private static int estimateRayCount(int minX, int minY, int minZ,
                                        int maxX, int maxY, int maxZ,
                                        int grid, double margin) {
        int faces = 0;
        if (cameraPos.x < minX - margin || cameraPos.x > maxX + margin) faces++;
        if (cameraPos.y < minY - margin || cameraPos.y > maxY + margin) faces++;
        if (cameraPos.z < minZ - margin || cameraPos.z > maxZ + margin) faces++;
        return faces * grid * grid;
    }

    private static void ensureAccessors(Class<?> type) throws NoSuchMethodException {
        if (getChunkX != null && getChunkX.getDeclaringClass().isAssignableFrom(type)) {
            return;
        }
        getChunkX = type.getMethod("getChunkX");
        getChunkY = type.getMethod("getChunkY");
        getChunkZ = type.getMethod("getChunkZ");
        isTickable = type.getMethod("isTickable");
        getData = type.getMethod("getData");
        getBlockEntities = getData.getReturnType().getMethod("getBlockEntities");
        getGlobalBlockEntities = getData.getReturnType().getMethod("getGlobalBlockEntities");
    }

    private static boolean isNonEmptyCollection(Object value) {
        if (value instanceof java.util.Collection) {
            return !((java.util.Collection<?>) value).isEmpty();
        }
        if (value instanceof java.util.Map) {
            return !((java.util.Map<?, ?>) value).isEmpty();
        }
        return value != null && value.getClass().isArray()
                && java.lang.reflect.Array.getLength(value) > 0;
    }

    private static boolean isEntireSectionOccluded(World world,
                                                    int minX, int minY, int minZ,
                                                    int maxX, int maxY, int maxZ,
                                                    int grid, double margin) {
        Vec3d start = cameraPos;
        boolean sampledAnyFace = false;

        // Expand the candidate bounds so a sight line must be blocked slightly
        // beyond the real section silhouette before the section can be skipped.
        double boxMinX = minX - margin;
        double boxMinY = minY - margin;
        double boxMinZ = minZ - margin;
        double boxMaxX = maxX + margin;
        double boxMaxY = maxY + margin;
        double boxMaxZ = maxZ + margin;

        if (start.x < boxMinX || start.x > boxMaxX) {
            sampledAnyFace = true;
            double faceX = start.x < boxMinX ? boxMinX + 0.015D : boxMaxX - 0.015D;
            if (!testFace(world, start, 0, faceX, boxMinY, boxMinZ, boxMaxY, boxMaxZ,
                    boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ, grid)) {
                return false;
            }
        }

        if (start.y < boxMinY || start.y > boxMaxY) {
            sampledAnyFace = true;
            double faceY = start.y < boxMinY ? boxMinY + 0.015D : boxMaxY - 0.015D;
            if (!testFace(world, start, 1, faceY, boxMinX, boxMinZ, boxMaxX, boxMaxZ,
                    boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ, grid)) {
                return false;
            }
        }

        if (start.z < boxMinZ || start.z > boxMaxZ) {
            sampledAnyFace = true;
            double faceZ = start.z < boxMinZ ? boxMinZ + 0.015D : boxMaxZ - 0.015D;
            if (!testFace(world, start, 2, faceZ, boxMinX, boxMinY, boxMaxX, boxMaxY,
                    boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ, grid)) {
                return false;
            }
        }

        return sampledAnyFace;
    }

    /**
     * Every sampled ray must encounter an opaque full cube before it reaches
     * the expanded section bounds. Scalar endpoints avoid allocating a Vec3d
     * for every sample.
     */
    private static boolean testFace(World world, Vec3d start,
                                    int axis, double faceCoordinate,
                                    double lowA, double lowB, double highA, double highB,
                                    double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ,
                                    int grid) {
        for (int a = 0; a < grid; a++) {
            double sampleA = VectorMath.lerp(lowA + 0.025D, highA - 0.025D,
                    grid == 1 ? 0.5D : (double) a / (grid - 1));
            for (int b = 0; b < grid; b++) {
                double sampleB = VectorMath.lerp(lowB + 0.025D, highB - 0.025D,
                        grid == 1 ? 0.5D : (double) b / (grid - 1));
                double endX;
                double endY;
                double endZ;
                if (axis == 0) {
                    endX = faceCoordinate;
                    endY = sampleA;
                    endZ = sampleB;
                } else if (axis == 1) {
                    endX = sampleA;
                    endY = faceCoordinate;
                    endZ = sampleB;
                } else {
                    endX = sampleA;
                    endY = sampleB;
                    endZ = faceCoordinate;
                }

                if (!isRayOccludedBeforeBox(start.x, start.y, start.z,
                        endX, endY, endZ, minX, minY, minZ, maxX, maxY, maxZ)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Uses the shared allocation-free DDA instead of constructing a
     * RaycastContext, endpoint Vec3d, and BlockHitResult for each sample.
     * Unknown/unloaded chunks and all uncertain cases fail open.
     */
    private static boolean isRayOccludedBeforeBox(double startX, double startY, double startZ,
                                                   double endX, double endY, double endZ,
                                                   double minX, double minY, double minZ,
                                                   double maxX, double maxY, double maxZ) {
        if (cullingStartNanos == 0L || System.nanoTime() - cullingStartNanos >= quality.maxNanos) {
            currentTestBudgetAborted = true;
            sectionsSkippedByTimeBudgetThisFrame++;
            return false;
        }

        double entryT = BoundingBoxMath.rayBoxEntryFraction(
                startX, startY, startZ, endX, endY, endZ,
                minX, minY, minZ, maxX, maxY, maxZ);
        if (Double.isInfinite(entryT) || entryT <= 0.0D || entryT <= 0.0015D) {
            return false;
        }

        double rayLengthSquared = DistanceMath.euclideanSq(
                endX - startX, endY - startY, endZ - startZ);
        if (rayLengthSquared < 1.0E-8D) {
            return false;
        }

        raycastsThisFrame++;
        SECTION_RAY_ACCESS.beginRay();
        boolean blocked = VoxelRayTracer.isBlocked(
                startX, startY, startZ, endX, endY, endZ,
                floorBlock(endX), floorBlock(endY), floorBlock(endZ),
                MAX_SECTION_RAY_STEPS, SECTION_RAY_ACCESS);

        // A ray crossing an unloaded chunk cannot establish a continuous
        // occlusion path, even if a later loaded voxel happens to be opaque.
        if (SECTION_RAY_ACCESS.hitUnknownChunk()) {
            return false;
        }

        // Do not cache a result if the DDA itself consumed the remaining budget.
        if (System.nanoTime() - cullingStartNanos >= quality.maxNanos) {
            currentTestBudgetAborted = true;
            sectionsSkippedByTimeBudgetThisFrame++;
            return false;
        }
        return blocked;
    }

    private static int floorBlock(double coordinate) {
        int truncated = (int) coordinate;
        return coordinate < truncated ? truncated - 1 : truncated;
    }

    /** Reuses one mutable position; no BlockPos allocation occurs per DDA step. */
    private static final class SectionRayAccess implements VoxelRayTracer.OcclusionView {
        private World world;
        private final BlockPos.Mutable pos = new BlockPos.Mutable();
        private int lastChunkX;
        private int lastChunkZ;
        private boolean lastChunkLoaded;
        private boolean chunkKnown;
        private boolean unknownChunk;

        void setWorld(World world) {
            this.world = world;
            this.chunkKnown = false;
            this.unknownChunk = false;
        }

        void beginRay() {
            this.chunkKnown = false;
            this.unknownChunk = false;
        }

        boolean hitUnknownChunk() {
            return unknownChunk;
        }

        boolean isCameraVoxelClear(double x, double y, double z) {
            if (world == null) return false;
            int blockX = floorBlock(x);
            int blockY = floorBlock(y);
            int blockZ = floorBlock(z);
            if (!isChunkLoaded(blockX, blockZ)) return false;
            try {
                pos.set(blockX, blockY, blockZ);
                BlockState state = world.getBlockState(pos);
                return state == null || !state.isOpaqueFullCube(world, pos);
            } catch (RuntimeException unavailable) {
                return false;
            }
        }

        @Override
        public boolean isOpaqueFullCube(int x, int y, int z) {
            if (world == null || !isChunkLoaded(x, z)) {
                unknownChunk = true;
                return false;
            }
            pos.set(x, y, z);
            BlockState state = world.getBlockState(pos);
            return state != null && state.isOpaqueFullCube(world, pos);
        }

        private boolean isChunkLoaded(int blockX, int blockZ) {
            int chunkX = blockX >> 4;
            int chunkZ = blockZ >> 4;
            if (!chunkKnown || chunkX != lastChunkX || chunkZ != lastChunkZ) {
                lastChunkX = chunkX;
                lastChunkZ = chunkZ;
                lastChunkLoaded = world.isChunkLoaded(chunkX, chunkZ);
                chunkKnown = true;
            }
            return lastChunkLoaded;
        }
    }

    private static long packSectionPos(int x, int y, int z) {
        long lx = ((long) x) & 0x3FFFFFFL;
        long lz = ((long) z) & 0x3FFFFFFL;
        long ly = ((long) y) & 0xFFFL;
        return (lx << 38) | (lz << 12) | ly;
    }
}
