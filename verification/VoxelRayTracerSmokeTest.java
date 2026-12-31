package dev.mohit.ultracull;

/** Small standalone regression suite for the allocation-free voxel DDA. */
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
    }
}
