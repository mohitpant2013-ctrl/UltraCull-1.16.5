package dev.mohit.ultracull;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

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
        FAST("Fast", 3, 320, 96.0D, 0.55D),
        BALANCED("Balanced", 5, 400, 128.0D, 0.70D),
        PRECISE("Precise", 7, 560, 144.0D, 0.90D);

        public final String label;
        public final int grid;
        public final int rayBudget;
        public final double maxDistance;
        public final double margin;

        Quality(String label, int grid, int rayBudget, double maxDistance, double margin) {
            this.label = label;
            this.grid = grid;
            this.rayBudget = rayBudget;
            this.maxDistance = maxDistance;
            this.margin = margin;
        }

        public Quality next() {
            Quality[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    private static final double MIN_CULL_DISTANCE_SQUARED = 24.0D * 24.0D;
    private static final int MAX_CACHE_ENTRIES = 8192;
    private static final double CAMERA_POSITION_EPSILON = 0.035D;
    private static final float CAMERA_ANGLE_EPSILON = 0.10F;

    private static volatile boolean enabled = true;
    private static volatile Quality quality = Quality.BALANCED;
    private static Camera camera;
    private static Vec3d cameraPos;
    private static double previousX;
    private static double previousY;
    private static double previousZ;
    private static float previousYaw;
    private static float previousPitch;
    private static World previousWorld;
    private static boolean cameraMovedThisFrame;

    private static int raycastsThisFrame;
    private static int sectionsConsideredThisFrame;
    private static int sectionsTestedThisFrame;
    private static int sectionsCulledThisFrame;
    private static int sectionsSkippedByBudgetThisFrame;

    // LRU cache: old entries roll out gradually instead of clearing the whole cache.
    private static final Map<Long, Boolean> visibilityCache = new LinkedHashMap<Long, Boolean>(
            MAX_CACHE_ENTRIES, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > MAX_CACHE_ENTRIES;
        }
    };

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
        visibilityCache.clear();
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

    public static int getSectionsSkippedByBudgetThisFrame() {
        return sectionsSkippedByBudgetThisFrame;
    }

    public static int getCacheSize() {
        return visibilityCache.size();
    }

    public static boolean didCameraMoveThisFrame() {
        return cameraMovedThisFrame;
    }

    public static void beginFrame(Camera activeCamera) {
        camera = activeCamera;
        cameraPos = activeCamera == null ? null : activeCamera.getPos();
        raycastsThisFrame = 0;
        sectionsConsideredThisFrame = 0;
        sectionsTestedThisFrame = 0;
        sectionsCulledThisFrame = 0;
        sectionsSkippedByBudgetThisFrame = 0;

        MinecraftClient client = MinecraftClient.getInstance();
        World world = client.world;
        if (world == null || cameraPos == null) {
            visibilityCache.clear();
            cameraMovedThisFrame = true;
            previousWorld = world;
            return;
        }

        boolean cameraMoved = Math.abs(cameraPos.x - previousX) > CAMERA_POSITION_EPSILON
                || Math.abs(cameraPos.y - previousY) > CAMERA_POSITION_EPSILON
                || Math.abs(cameraPos.z - previousZ) > CAMERA_POSITION_EPSILON
                || angleDifference(activeCamera.getYaw(), previousYaw) > CAMERA_ANGLE_EPSILON
                || angleDifference(activeCamera.getPitch(), previousPitch) > CAMERA_ANGLE_EPSILON;

        cameraMovedThisFrame = world != previousWorld || cameraMoved;
        if (cameraMovedThisFrame) {
            // Cached occlusion is view-dependent. Never reuse it after a view change.
            visibilityCache.clear();
        }

        previousWorld = world;
        previousX = cameraPos.x;
        previousY = cameraPos.y;
        previousZ = cameraPos.z;
        previousYaw = activeCamera.getYaw();
        previousPitch = activeCamera.getPitch();
    }

    private static float angleDifference(float a, float b) {
        float difference = (a - b) % 360.0F;
        if (difference > 180.0F) difference -= 360.0F;
        if (difference < -180.0F) difference += 360.0F;
        return Math.abs(difference);
    }

    public static boolean shouldCull(Object sodiumRenderSection) {
        if (!enabled || camera == null || cameraPos == null || sodiumRenderSection == null) {
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        World world = client.world;
        if (world == null || client.player == null) {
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
        double distanceSquared = dx * dx + dy * dy + dz * dz;
        if (distanceSquared < MIN_CULL_DISTANCE_SQUARED
                || distanceSquared > quality.maxDistance * quality.maxDistance) {
            return false;
        }

        long key = packSectionPos(chunkX, chunkY, chunkZ);
        Boolean cached = visibilityCache.get(key);
        if (cached != null) {
            if (cached.booleanValue()) {
                sectionsCulledThisFrame++;
                return true;
            }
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
        boolean occluded = isEntireSectionOccluded(world, client, minX, minY, minZ,
                maxX, maxY, maxZ, quality.grid, quality.margin);
        visibilityCache.put(key, Boolean.valueOf(occluded));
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
        return value instanceof java.util.Collection
                && !((java.util.Collection<?>) value).isEmpty();
    }

    private static boolean isEntireSectionOccluded(World world, MinecraftClient client,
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
            if (!testFace(world, client, start, 0, faceX, boxMinY, boxMinZ, boxMaxY, boxMaxZ,
                    boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ, grid)) {
                return false;
            }
        }

        if (start.y < boxMinY || start.y > boxMaxY) {
            sampledAnyFace = true;
            double faceY = start.y < boxMinY ? boxMinY + 0.015D : boxMaxY - 0.015D;
            if (!testFace(world, client, start, 1, faceY, boxMinX, boxMinZ, boxMaxX, boxMaxZ,
                    boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ, grid)) {
                return false;
            }
        }

        if (start.z < boxMinZ || start.z > boxMaxZ) {
            sampledAnyFace = true;
            double faceZ = start.z < boxMinZ ? boxMinZ + 0.015D : boxMaxZ - 0.015D;
            if (!testFace(world, client, start, 2, faceZ, boxMinX, boxMinY, boxMaxX, boxMaxY,
                    boxMinX, boxMinY, boxMinZ, boxMaxX, boxMaxY, boxMaxZ, grid)) {
                return false;
            }
        }

        return sampledAnyFace;
    }

    /** Every boundary-inclusive sample ray must hit an opaque full cube before the section box. */
    private static boolean testFace(World world, MinecraftClient client, Vec3d start,
                                    int axis, double faceCoordinate,
                                    double lowA, double lowB, double highA, double highB,
                                    double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ,
                                    int grid) {
        for (int a = 0; a < grid; a++) {
            double sampleA = lerp(lowA + 0.025D, highA - 0.025D,
                    grid == 1 ? 0.5D : (double) a / (grid - 1));
            for (int b = 0; b < grid; b++) {
                double sampleB = lerp(lowB + 0.025D, highB - 0.025D,
                        grid == 1 ? 0.5D : (double) b / (grid - 1));
                Vec3d end;
                if (axis == 0) {
                    end = new Vec3d(faceCoordinate, sampleA, sampleB);
                } else if (axis == 1) {
                    end = new Vec3d(sampleA, faceCoordinate, sampleB);
                } else {
                    end = new Vec3d(sampleA, sampleB, faceCoordinate);
                }

                if (!isRayOccludedBeforeBox(world, client, start, end,
                        minX, minY, minZ, maxX, maxY, maxZ)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isRayOccludedBeforeBox(World world, MinecraftClient client,
                                                   Vec3d start, Vec3d end,
                                                   double minX, double minY, double minZ,
                                                   double maxX, double maxY, double maxZ) {
        double entryT = rayBoxEntry(start, end, minX, minY, minZ, maxX, maxY, maxZ);
        if (Double.isInfinite(entryT) || entryT <= 0.0D) {
            return false;
        }

        raycastsThisFrame++;
        BlockHitResult hit = world.raycast(new RaycastContext(
                start,
                end,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                client.player
        ));

        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        BlockPos hitPos = hit.getBlockPos();
        BlockState hitState = world.getBlockState(hitPos);
        if (!hitState.isOpaqueFullCube(world, hitPos)) {
            return false;
        }

        double entryBeforeMargin = entryT - 0.0015D;
        if (entryBeforeMargin <= 0.0D) {
            return false;
        }
        double rayLengthSquared = start.squaredDistanceTo(end);
        if (rayLengthSquared < 1.0E-8D) {
            return false;
        }

        // Squared-distance comparison avoids a square root for every raycast.
        return start.squaredDistanceTo(hit.getPos())
                < entryBeforeMargin * entryBeforeMargin * rayLengthSquared;
    }

    private static double rayBoxEntry(Vec3d start, Vec3d end,
                                      double minX, double minY, double minZ,
                                      double maxX, double maxY, double maxZ) {
        double dx = end.x - start.x;
        double dy = end.y - start.y;
        double dz = end.z - start.z;
        double tMin = 0.0D;
        double tMax = 1.0D;

        if (Math.abs(dx) < 1.0E-9D) {
            if (start.x < minX || start.x > maxX) return Double.POSITIVE_INFINITY;
        } else {
            double t1 = (minX - start.x) / dx;
            double t2 = (maxX - start.x) / dx;
            if (t1 > t2) { double swap = t1; t1 = t2; t2 = swap; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return Double.POSITIVE_INFINITY;
        }

        if (Math.abs(dy) < 1.0E-9D) {
            if (start.y < minY || start.y > maxY) return Double.POSITIVE_INFINITY;
        } else {
            double t1 = (minY - start.y) / dy;
            double t2 = (maxY - start.y) / dy;
            if (t1 > t2) { double swap = t1; t1 = t2; t2 = swap; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return Double.POSITIVE_INFINITY;
        }

        if (Math.abs(dz) < 1.0E-9D) {
            if (start.z < minZ || start.z > maxZ) return Double.POSITIVE_INFINITY;
        } else {
            double t1 = (minZ - start.z) / dz;
            double t2 = (maxZ - start.z) / dz;
            if (t1 > t2) { double swap = t1; t1 = t2; t2 = swap; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return Double.POSITIVE_INFINITY;
        }

        return tMin;
    }

    private static double lerp(double start, double end, double delta) {
        return start + (end - start) * delta;
    }

    private static long packSectionPos(int x, int y, int z) {
        long lx = ((long) x) & 0x3FFFFFFL;
        long lz = ((long) z) & 0x3FFFFFFL;
        long ly = ((long) y) & 0xFFFL;
        return (lx << 38) | (lz << 12) | ly;
    }
}
