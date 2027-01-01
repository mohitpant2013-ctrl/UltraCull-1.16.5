package dev.mohit.ultracull;

import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;

/**
 * Hard horizontal render radius for low-end systems.
 *
 * Sections outside the square radius are not submitted to Sodium's render list
 * or rebuild scheduler. Client/server chunk data is not unloaded.
 */
public final class HorizontalRenderLimiter {
    private static volatile boolean enabled = true;
    private static volatile int radiusChunks = 8;
    private static int cameraChunkX;
    private static int cameraChunkZ;
    private static boolean cameraValid;
    private static int skippedThisFrame;

    private HorizontalRenderLimiter() {}

    public static void configureFromConfig(boolean active, int radius) {
        radiusChunks = HorizontalRenderWindowMath.clampRadius(radius);
        enabled = active;
        skippedThisFrame = 0;
    }

    public static boolean isEnabled() { return enabled; }

    public static boolean toggleEnabled() {
        enabled = !enabled;
        return enabled;
    }

    public static int getRadiusChunks() { return radiusChunks; }
    public static int getSkippedThisFrame() { return skippedThisFrame; }

    /** Called at the start of Sodium's section graph update. */
    public static void beginFrame(Camera camera) {
        skippedThisFrame = 0;
        if (!enabled || camera == null) {
            cameraValid = false;
            return;
        }
        Vec3d pos = camera.getPos();
        if (pos == null || !Double.isFinite(pos.x) || !Double.isFinite(pos.z)) {
            cameraValid = false;
            return;
        }
        cameraChunkX = ((int) Math.floor(pos.x)) >> 4;
        cameraChunkZ = ((int) Math.floor(pos.z)) >> 4;
        cameraValid = true;
    }

    /** Any missing/mismatched Sodium accessor fails open instead of hiding terrain. */
    public static boolean shouldSkip(Object renderSection) {
        if (!enabled || !cameraValid || renderSection == null
                || !(renderSection instanceof SodiumRenderSectionAccess)) {
            return false;
        }
        try {
            SodiumRenderSectionAccess section = (SodiumRenderSectionAccess) renderSection;
            boolean skip = HorizontalRenderWindowMath.outsideSquare(
                    section.ultracull$getChunkX(), section.ultracull$getChunkZ(),
                    cameraChunkX, cameraChunkZ, radiusChunks);
            if (skip) skippedThisFrame++;
            return skip;
        } catch (Throwable incompatibleSodium) {
            return false;
        }
    }
}
