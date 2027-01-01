package dev.mohit.ultracull;

/** Pure vertical-window math for Minecraft 1.16.5's 16-section world height. */
public final class VerticalSectionWindowMath {
    public static final int WORLD_SECTIONS = 16;

    private VerticalSectionWindowMath() {
    }

    public static int clampWindowSections(int requested) {
        return Math.max(1, Math.min(WORLD_SECTIONS, requested));
    }

    public static int[] calculateWindow(int centerSection, int requestedSections) {
        int count = clampWindowSections(requestedSections);
        int center = Math.max(0, Math.min(WORLD_SECTIONS - 1, centerSection));

        int min = center - (count / 2);
        int max = min + count - 1;

        if (min < 0) {
            max -= min;
            min = 0;
        }
        if (max >= WORLD_SECTIONS) {
            min -= max - (WORLD_SECTIONS - 1);
            max = WORLD_SECTIONS - 1;
        }
        if (min < 0) {
            min = 0;
        }

        return new int[]{min, max};
    }

    public static boolean isInside(int sectionY, int minSection, int maxSection) {
        return sectionY >= minSection && sectionY <= maxSection;
    }
}
