package dev.mohit.ultracull;

import dev.mohit.ultracull.math.BoundingBoxMath;
import dev.mohit.ultracull.math.DistanceMath;
import dev.mohit.ultracull.math.VectorMath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Regression suite for DDA, progressive uploads, worker policy and vertical render windows. */
public final class VoxelRayTracerSmokeTest {
    private static void check(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        System.out.println("PASS: " + name);
    }

    public static void main(String[] args) {
        final boolean[][][] world = new boolean[8][8][8];
        VoxelRayTracer.OcclusionView view = new VoxelRayTracer.OcclusionView() {
            @Override public boolean isOpaqueFullCube(int x, int y, int z) {
                if (x < 0 || y < 0 || z < 0 || x >= 8 || y >= 8 || z >= 8) {
                    throw new IndexOutOfBoundsException("outside test world");
                }
                return world[x][y][z];
            }
        };

        world[2][0][0] = true;
        check("opaque voxel blocks a straight ray", VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 4.015, 0.5, 0.5, 4, 0, 0, 64, view));

        world[2][0][0] = false;
        check("clear ray remains visible", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 4.015, 0.5, 0.5, 4, 0, 0, 64, view));

        world[4][0][0] = true;
        check("target block is never treated as its own occluder", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 4.015, 0.5, 0.5, 4, 0, 0, 64, view));
        world[4][0][0] = false;

        world[1][0][0] = true;
        check("exact corner touch does not count a side voxel", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 2.5, 2.5, 0.5, 2, 2, 0, 64, view));
        world[1][0][0] = false;
        world[1][1][0] = true;
        check("diagonal voxel blocks after a corner crossing", VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 2.5, 2.5, 0.5, 2, 2, 0, 64, view));
        world[1][1][0] = false;

        check("out-of-snapshot access fails open", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 12.0, 0.5, 0.5, 12, 0, 0, 64, view));
        check("zero-length ray fails open", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0, 0, 0, 64, view));
        check("step limit fails open", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 7.5, 0.5, 0.5, 7, 0, 0, 2, view));

        final boolean[][][] longWorld = new boolean[140][1][1];
        longWorld[100][0][0] = true;
        VoxelRayTracer.OcclusionView longView = new VoxelRayTracer.OcclusionView() {
            @Override public boolean isOpaqueFullCube(int x, int y, int z) {
                if (x < 0 || x >= longWorld.length || y != 0 || z != 0) {
                    throw new IndexOutOfBoundsException("outside long test world");
                }
                return longWorld[x][y][z];
            }
        };
        check("128-step section DDA detects a distant blocker", VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 120.015, 0.5, 0.5, 120, 0, 0, 128, longView));
        check("64-step DDA remains fail-open before a distant blocker", !VoxelRayTracer.isBlocked(
                0.5, 0.5, 0.5, 120.015, 0.5, 0.5, 120, 0, 0, 64, longView));

        check("distance helper uses squared Euclidean distance",
                DistanceMath.euclideanSq(3.0D, 4.0D, 0.0D) == 25.0D);
        check("distance range helper compares squared values",
                DistanceMath.isWithinSq(25.0D, 25.0D)
                        && !DistanceMath.isWithinSq(25.1D, 25.0D));
        check("AABB intersection detects overlapping boxes",
                BoundingBoxMath.intersects(0, 0, 0, 2, 2, 2, 1, 1, 1, 3, 3, 3));
        check("AABB intersection rejects touching-only boxes",
                !BoundingBoxMath.intersects(0, 0, 0, 1, 1, 1, 1, 0, 0, 2, 1, 1));
        check("ray AABB helper returns entry fraction",
                Math.abs(BoundingBoxMath.rayBoxEntryFraction(
                        -1, 0.5D, 0.5D, 2, 0.5D, 0.5D,
                        0, 0, 0, 1, 1, 1) - (1.0D / 3.0D)) < 1.0E-9D);
        check("vector lerp helper interpolates",
                VectorMath.lerp(10.0D, 20.0D, 0.25D) == 12.5D);
        final double[] normalized = new double[3];
        VectorMath.normalize(normalized, 0.0D, 3.0D, 4.0D);
        check("vector normalize helper returns unit vector",
                Math.abs(VectorMath.lengthSquared(normalized[0], normalized[1], normalized[2])
                        - 1.0D) < 1.0E-9D);

        PrimitiveVisibilityCache cache = new PrimitiveVisibilityCache(8);
        check("primitive visibility cache starts empty", cache.size() == 0 && cache.capacity() == 8);
        cache.put(1001L, (byte) 1);
        cache.put(1002L, (byte) 2);
        check("primitive cache stores occluded and visible states",
                cache.get(1001L) == 1 && cache.get(1002L) == 2);
        check("primitive cache misses unknown keys", cache.get(9999L) == 0);
        check("primitive cache tracks occupied slots", cache.size() == 2);
        cache.clear();
        check("primitive cache clears without stale entries",
                cache.size() == 0 && cache.get(1001L) == 0);
        PrimitiveVisibilityCache collisionCache = new PrimitiveVisibilityCache(2);
        long firstKey = 11L;
        collisionCache.put(firstKey, (byte) 1);
        long replacementKey = 12L;
        while (collisionCache.get(firstKey) != 0 && replacementKey < 100000L) {
            collisionCache.put(replacementKey, (byte) 2);
            replacementKey++;
        }
        long lastInsertedKey = replacementKey - 1L;
        check("direct-mapped cache collision evicts only a hint",
                collisionCache.get(firstKey) == 0
                        && collisionCache.get(lastInsertedKey) == 2
                        && collisionCache.size() <= collisionCache.capacity());

        verifyProgressiveUploadBatches();
        verifyWorkerCountPolicy();
        verifyVerticalWindowMath();
        verifyHorizontalRenderWindowMath();
    }

    private static void verifyProgressiveUploadBatches() {
        List<Integer> pending = new ArrayList<>();
        for (int i = 0; i < 53; i++) pending.add(i);

        Iterator<Integer> source = pending.iterator();
        List<Integer> uploaded = new ArrayList<>();
        boolean bounded = true;
        int frames = 0;

        while (source.hasNext()) {
            Iterator<Integer> frameBatch = ProgressiveChunkUploads.limit(source, 7);
            int count = 0;
            while (frameBatch.hasNext()) {
                uploaded.add(frameBatch.next());
                count++;
            }
            bounded &= count > 0 && count <= 7;
            frames++;
        }

        check("progressive uploads stay within each frame batch limit", bounded);
        check("progressive upload batches preserve FIFO order and lose no results",
                uploaded.equals(pending) && frames == 8);

        ProgressiveChunkUploads.setEnabled(false);
        Iterator<Integer> untouched = Collections.<Integer>emptyList().iterator();
        check("disabled progressive uploads pass through the original iterator",
                ProgressiveChunkUploads.limit(untouched) == untouched);
        ProgressiveChunkUploads.setEnabled(true);
    }

    private static void verifyWorkerCountPolicy() {
        check("auto worker mode reserves one processor", WorkerCountMath.calculate(8, "auto") == 7);
        check("auto worker mode keeps one worker on single-core systems",
                WorkerCountMath.calculate(1, "auto") == 1);
        check("all worker mode uses every available processor",
                WorkerCountMath.calculate(8, "all") == 8);
        check("fixed worker mode uses the requested count",
                WorkerCountMath.calculate(8, "3") == 3);
        check("fixed worker mode is clamped to available processors",
                WorkerCountMath.calculate(4, "9") == 4);
        check("invalid worker mode safely falls back to auto",
                WorkerCountMath.calculate(8, "invalid") == 7);
        check("zero processor reports are safely clamped",
                WorkerCountMath.calculate(0, "all") == 1);
        check("auto preserves Sodium's lower default",
                WorkerCountMath.applyToSodiumDefault(3, 8, "auto") == 3);
        check("auto clamps Sodium's default to leave one processor free",
                WorkerCountMath.applyToSodiumDefault(8, 8, "auto") == 7);
        check("all overrides Sodium's lower optimal count",
                WorkerCountMath.applyToSodiumDefault(3, 8, "all") == 8);
        check("fixed worker count overrides Sodium's lower optimal count",
                WorkerCountMath.applyToSodiumDefault(2, 8, "5") == 5);
        check("invalid worker mode safely falls back to automatic ceiling",
                WorkerCountMath.applyToSodiumDefault(8, 8, "invalid") == 7);
    }

    private static void verifyHorizontalRenderWindowMath() {
        check("horizontal radius keeps the camera chunk visible",
                !HorizontalRenderWindowMath.outsideSquare(0, 0, 0, 0, 8));
        check("horizontal radius keeps the positive edge visible",
                !HorizontalRenderWindowMath.outsideSquare(8, 0, 0, 0, 8));
        check("horizontal radius keeps the negative edge visible",
                !HorizontalRenderWindowMath.outsideSquare(-8, 0, 0, 0, 8));
        check("horizontal radius rejects a chunk beyond the positive edge",
                HorizontalRenderWindowMath.outsideSquare(9, 0, 0, 0, 8));
        check("horizontal radius rejects a chunk beyond the negative edge",
                HorizontalRenderWindowMath.outsideSquare(-9, 0, 0, 0, 8));
        check("horizontal square radius keeps its corner chunks",
                !HorizontalRenderWindowMath.outsideSquare(8, -8, 0, 0, 8));
        check("horizontal radius handles negative camera coordinates",
                !HorizontalRenderWindowMath.outsideSquare(-11, 4, -3, 4, 8));
        check("horizontal radius rejects beyond negative camera coordinates",
                HorizontalRenderWindowMath.outsideSquare(-12, 4, -3, 4, 8));
        check("horizontal radius clamps invalid settings",
                HorizontalRenderWindowMath.clampRadius(1) == 2
                        && HorizontalRenderWindowMath.clampRadius(99) == 32);
    }

    private static void verifyVerticalWindowMath() {
        int[] atLow = VerticalSectionWindowMath.calculateWindow(0, 8);
        check("vertical window clamps to bottom world sections",
                atLow[0] == 0 && atLow[1] == 7);

        int[] middle = VerticalSectionWindowMath.calculateWindow(8, 8);
        check("vertical window follows camera through middle sections",
                middle[0] == 4 && middle[1] == 11);

        int[] atHigh = VerticalSectionWindowMath.calculateWindow(15, 8);
        check("vertical window clamps to top world sections",
                atHigh[0] == 8 && atHigh[1] == 15);

        int[] full = VerticalSectionWindowMath.calculateWindow(8, 16);
        check("16-section window keeps the full vertical world",
                full[0] == 0 && full[1] == 15);

        check("section below active band is skipped",
                !VerticalSectionWindowMath.isInside(3, middle[0], middle[1]));
        check("section inside active band stays visible",
                VerticalSectionWindowMath.isInside(6, middle[0], middle[1]));
        check("section above active band is skipped",
                !VerticalSectionWindowMath.isInside(12, middle[0], middle[1]));
        check("requested vertical window is clamped to 1..16 sections",
                VerticalSectionWindowMath.clampWindowSections(100) == 16
                        && VerticalSectionWindowMath.clampWindowSections(0) == 1);
    }
}
