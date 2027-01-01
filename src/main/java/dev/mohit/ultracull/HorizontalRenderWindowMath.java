package dev.mohit.ultracull;

/** Pure square-radius chunk-window math for regression checks. */
public final class HorizontalRenderWindowMath {
    public static final int MIN_RADIUS_CHUNKS = 2;
    public static final int MAX_RADIUS_CHUNKS = 32;

    private HorizontalRenderWindowMath() {}

    public static int clampRadius(int requested) {
        return Math.max(MIN_RADIUS_CHUNKS, Math.min(MAX_RADIUS_CHUNKS, requested));
    }

    /** Sodium section coordinates are chunk coordinates (one unit = 16 blocks). */
    public static boolean outsideSquare(int sectionX, int sectionZ,
                                        int cameraChunkX, int cameraChunkZ,
                                        int radiusChunks) {
        long radius = Math.max(0, radiusChunks);
        long dx = (long) sectionX - cameraChunkX;
        long dz = (long) sectionZ - cameraChunkZ;
        return dx < -radius || dx > radius || dz < -radius || dz > radius;
    }
}
