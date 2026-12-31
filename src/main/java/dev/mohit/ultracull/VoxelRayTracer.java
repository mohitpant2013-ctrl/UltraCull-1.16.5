package dev.mohit.ultracull;

/**
 * Allocation-free voxel DDA ray traversal. This class is deliberately free of
 * Minecraft dependencies so its stepping behavior can be tested independently.
 */
public final class VoxelRayTracer {
    public interface OcclusionView {
        /** Returns true only for a known, opaque, full-cube voxel. */
        boolean isOpaqueFullCube(int x, int y, int z);
    }

    private VoxelRayTracer() {
    }

    /**
     * Tests whether an opaque full cube is encountered before the target voxel.
     * Any access failure is treated as visible (fail open), since callers may
     * be using a bounded chunk-build snapshot rather than the entire world.
     */
    public static boolean isBlocked(double startX, double startY, double startZ,
                                    double endX, double endY, double endZ,
                                    int targetX, int targetY, int targetZ,
                                    int maxSteps, OcclusionView view) {
        if (view == null || maxSteps <= 0) {
            return false;
        }

        double dx = endX - startX;
        double dy = endY - startY;
        double dz = endZ - startZ;
        if ((dx * dx + dy * dy + dz * dz) < 1.0E-10D) {
            return false;
        }

        int x = floor(startX);
        int y = floor(startY);
        int z = floor(startZ);
        if (x == targetX && y == targetY && z == targetZ) {
            return false;
        }

        int stepX = sign(dx);
        int stepY = sign(dy);
        int stepZ = sign(dz);

        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dx);
        double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dy);
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dz);

        double nextX = stepX > 0 ? (x + 1.0D) : x;
        double nextY = stepY > 0 ? (y + 1.0D) : y;
        double nextZ = stepZ > 0 ? (z + 1.0D) : z;

        double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY : (nextX - startX) / dx;
        double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY : (nextY - startY) / dy;
        double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : (nextZ - startZ) / dz;

        try {
            for (int step = 0; step < maxSteps; step++) {
                double t = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
                if (t > 1.000001D) {
                    return false;
                }

                // Advance every axis crossed at the same time. Stepping only
                // one axis on an exact edge/corner can incorrectly treat a
                // merely touching voxel as an occluder.
                final double tieEpsilon = 1.0E-10D;
                if (Math.abs(tMaxX - t) <= tieEpsilon) {
                    x += stepX;
                    tMaxX += tDeltaX;
                }
                if (Math.abs(tMaxY - t) <= tieEpsilon) {
                    y += stepY;
                    tMaxY += tDeltaY;
                }
                if (Math.abs(tMaxZ - t) <= tieEpsilon) {
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }

                if (x == targetX && y == targetY && z == targetZ) {
                    return false;
                }
                if (view.isOpaqueFullCube(x, y, z)) {
                    return true;
                }
            }
        } catch (RuntimeException outOfSnapshot) {
            return false;
        }

        // Reaching the step limit without finding a blocker is not proof.
        return false;
    }

    private static int sign(double value) {
        return value > 0.0D ? 1 : (value < 0.0D ? -1 : 0);
    }

    private static int floor(double value) {
        int truncated = (int) value;
        return value < truncated ? truncated - 1 : truncated;
    }
}
