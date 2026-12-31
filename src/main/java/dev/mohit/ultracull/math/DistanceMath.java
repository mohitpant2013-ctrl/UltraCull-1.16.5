package dev.mohit.ultracull.math;

/** Small, allocation-free scalar distance helpers adapted from the uploaded DeftFastMath source. */
public final class DistanceMath {
    public static double euclideanSq(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz;
    }

    public static double manhattan(double dx, double dy, double dz) {
        return Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
    }

    public static double chebyshev(double dx, double dy, double dz) {
        return Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
    }

    public static boolean isWithinSq(double distanceSquared, double maximumDistanceSquared) {
        return distanceSquared <= maximumDistanceSquared;
    }

    private DistanceMath() {
    }
}
