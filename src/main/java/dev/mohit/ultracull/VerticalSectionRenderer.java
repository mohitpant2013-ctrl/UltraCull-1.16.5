package dev.mohit.ultracull;

import net.minecraft.client.render.Camera;

import java.lang.reflect.Method;

/**
 * Camera-relative vertical render window for Sodium's 16 vertical sections.
 *
 * This suppresses mesh rebuild scheduling and drawing outside a moving vertical
 * band. It never unloads client-world chunks or edits world data.
 */
public final class VerticalSectionRenderer {
    private static final int SECTION_BLOCKS = 16;
    private static final int HYSTERESIS_BLOCKS = 2;

    private static volatile boolean enabled;
    private static volatile int windowSections = 8;

    private static int centerSection;
    private static boolean centerInitialized;
    private static int minSection;
    private static int maxSection = VerticalSectionWindowMath.WORLD_SECTIONS - 1;
    private static int skippedThisFrame;
    private static boolean cameraValid;

    private static volatile Class<?> cachedRenderClass;
    private static volatile Method getChunkY;

    private VerticalSectionRenderer() {
    }

    public static void configureFromConfig(boolean active, int sections) {
        enabled = active;
        windowSections = VerticalSectionWindowMath.clampWindowSections(sections);
        centerInitialized = false;
        skippedThisFrame = 0;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
        skippedThisFrame = 0;
    }

    public static boolean toggleEnabled() {
        enabled = !enabled;
        skippedThisFrame = 0;
        return enabled;
    }

    public static int getWindowSections() {
        return windowSections;
    }

    public static int getMinSection() {
        return minSection;
    }

    public static int getMaxSection() {
        return maxSection;
    }

    public static int getSkippedThisFrame() {
        return skippedThisFrame;
    }

    /** Called at the start of Sodium's chunk-render-manager update. */
    public static void beginFrame(Camera camera) {
        skippedThisFrame = 0;
        if (camera == null) {
            cameraValid = false;
            return;
        }

        double y = camera.getPos().y;
        if (!Double.isFinite(y)) {
            cameraValid = false;
            return;
        }
        cameraValid = true;

        if (!centerInitialized) {
            centerSection = clampSection(floorSection(y));
            centerInitialized = true;
        } else {
            // Move the window only after crossing a section boundary by an
            // extra 2 blocks; this avoids rapid flipping when hovering at a seam.
            while (centerSection < VerticalSectionWindowMath.WORLD_SECTIONS - 1
                    && y >= ((centerSection + 1) * SECTION_BLOCKS) + HYSTERESIS_BLOCKS) {
                centerSection++;
            }
            while (centerSection > 0
                    && y < (centerSection * SECTION_BLOCKS) - HYSTERESIS_BLOCKS) {
                centerSection--;
            }
        }

        int[] window = VerticalSectionWindowMath.calculateWindow(centerSection, windowSections);
        minSection = window[0];
        maxSection = window[1];
    }

    /**
     * Returns true only for a valid Sodium section outside the active vertical
     * window. Reflection/API mismatches fail open and keep the section visible.
     */
    public static boolean shouldSkip(Object renderSection) {
        if (!enabled || !cameraValid || renderSection == null
                || windowSections >= VerticalSectionWindowMath.WORLD_SECTIONS) {
            return false;
        }

        int sectionY = readSectionY(renderSection);
        if (sectionY < 0 || sectionY >= VerticalSectionWindowMath.WORLD_SECTIONS) {
            return false;
        }

        boolean skip = !VerticalSectionWindowMath.isInside(sectionY, minSection, maxSection);
        if (skip) {
            skippedThisFrame++;
        }
        return skip;
    }

    private static int readSectionY(Object renderSection) {
        Class<?> type = renderSection.getClass();
        Method getter = getChunkY;

        try {
            if (getter == null || cachedRenderClass == null
                    || !cachedRenderClass.isAssignableFrom(type)) {
                synchronized (VerticalSectionRenderer.class) {
                    getter = getChunkY;
                    if (getter == null || cachedRenderClass == null
                            || !cachedRenderClass.isAssignableFrom(type)) {
                        getter = type.getMethod("getChunkY");
                        getChunkY = getter;
                        cachedRenderClass = type;
                    }
                }
            }

            Object value = getter.invoke(renderSection);
            return value instanceof Number ? ((Number) value).intValue() : -1;
        } catch (Throwable incompatibleSodium) {
            return -1;
        }
    }

    private static int floorSection(double y) {
        return ((int) Math.floor(y)) >> 4;
    }

    private static int clampSection(int section) {
        return Math.max(0, Math.min(VerticalSectionWindowMath.WORLD_SECTIONS - 1, section));
    }
}
