package dev.mohit.ultracull.math;

/** Allocation-free AABB operations used by the section occlusion tests. */
public final class BoundingBoxMath {
    private static final double PARALLEL_EPSILON = 1.0E-9D;

    public static boolean intersects(double ax1, double ay1, double az1,
                                      double ax2, double ay2, double az2,
                                      double bx1, double by1, double bz1,
                                      double bx2, double by2, double bz2) {
        return ax1 < bx2 && ax2 > bx1
                && ay1 < by2 && ay2 > by1
                && az1 < bz2 && az2 > bz1;
    }

    public static boolean contains(double px, double py, double pz,
                                    double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
        return px >= minX && px <= maxX
                && py >= minY && py <= maxY
                && pz >= minZ && pz <= maxZ;
    }

    public static double pointDistanceSquared(double px, double py, double pz,
                                               double minX, double minY, double minZ,
                                               double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - px, px - maxX), 0.0D);
        double dy = Math.max(Math.max(minY - py, py - maxY), 0.0D);
        double dz = Math.max(Math.max(minZ - pz, pz - maxZ), 0.0D);
        return DistanceMath.euclideanSq(dx, dy, dz);
    }

    /**
     * Returns the first segment parameter t in [0, 1] where the segment enters
     * an axis-aligned box, or positive infinity when it misses. No objects are
     * allocated. A start point inside the box returns 0.
     */
    public static double rayBoxEntryFraction(double startX, double startY, double startZ,
                                             double endX, double endY, double endZ,
                                             double minX, double minY, double minZ,
                                             double maxX, double maxY, double maxZ) {
        double dx = endX - startX;
        double dy = endY - startY;
        double dz = endZ - startZ;
        double tMin = 0.0D;
        double tMax = 1.0D;

        if (Math.abs(dx) < PARALLEL_EPSILON) {
            if (startX < minX || startX > maxX) return Double.POSITIVE_INFINITY;
        } else {
            double t1 = (minX - startX) / dx;
            double t2 = (maxX - startX) / dx;
            if (t1 > t2) { double swap = t1; t1 = t2; t2 = swap; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return Double.POSITIVE_INFINITY;
        }

        if (Math.abs(dy) < PARALLEL_EPSILON) {
            if (startY < minY || startY > maxY) return Double.POSITIVE_INFINITY;
        } else {
            double t1 = (minY - startY) / dy;
            double t2 = (maxY - startY) / dy;
            if (t1 > t2) { double swap = t1; t1 = t2; t2 = swap; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return Double.POSITIVE_INFINITY;
        }

        if (Math.abs(dz) < PARALLEL_EPSILON) {
            if (startZ < minZ || startZ > maxZ) return Double.POSITIVE_INFINITY;
        } else {
            double t1 = (minZ - startZ) / dz;
            double t2 = (maxZ - startZ) / dz;
            if (t1 > t2) { double swap = t1; t1 = t2; t2 = swap; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return Double.POSITIVE_INFINITY;
        }

        return tMin;
    }

    private BoundingBoxMath() {
    }
}
