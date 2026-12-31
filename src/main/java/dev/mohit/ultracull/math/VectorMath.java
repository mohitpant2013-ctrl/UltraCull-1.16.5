package dev.mohit.ultracull.math;

/** Allocation-free vector scalar helpers adapted from the uploaded DeftFastMath source. */
public final class VectorMath {
    public static double dot(double ax, double ay, double az,
                             double bx, double by, double bz) {
        return ax * bx + ay * by + az * bz;
    }

    public static double lengthSquared(double x, double y, double z) {
        return DistanceMath.euclideanSq(x, y, z);
    }

    public static double lerp(double start, double end, double amount) {
        return start + (end - start) * amount;
    }

    public static void normalize(double[] out, double x, double y, double z) {
        if (out == null || out.length < 3) {
            throw new IllegalArgumentException("out must contain at least three values");
        }
        double lengthSquared = lengthSquared(x, y, z);
        if (lengthSquared > 1.0E-12D) {
            double inverseLength = 1.0D / Math.sqrt(lengthSquared);
            out[0] = x * inverseLength;
            out[1] = y * inverseLength;
            out[2] = z * inverseLength;
        } else {
            out[0] = 0.0D;
            out[1] = 0.0D;
            out[2] = 0.0D;
        }
    }

    private VectorMath() {
    }
}
