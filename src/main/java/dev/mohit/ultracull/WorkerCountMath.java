package dev.mohit.ultracull;

import java.util.Locale;

/** Pure worker-count policy; kept free of Fabric/Minecraft dependencies for regression tests. */
public final class WorkerCountMath {
    private WorkerCountMath() {
    }

    public static int calculate(int availableProcessors, String requestedMode) {
        int available = Math.max(1, availableProcessors);
        String mode = normalize(requestedMode);

        if ("all".equals(mode) || "max".equals(mode)) {
            return available;
        }
        if ("auto".equals(mode) || mode.isEmpty()) {
            return Math.max(1, available - 1);
        }
        try {
            int requested = Integer.parseInt(mode);
            if (requested < 1) return Math.max(1, available - 1);
            return Math.min(requested, available);
        } catch (NumberFormatException invalidMode) {
            return Math.max(1, available - 1);
        }
    }

    /**
     * Auto preserves Sodium's default with an available-processors-minus-one
     * ceiling. Explicit "all"/"max" and positive integers override it.
     */
    public static int applyToSodiumDefault(int sodiumDefault, int availableProcessors,
                                           String requestedMode) {
        int available = Math.max(1, availableProcessors);
        String mode = normalize(requestedMode);
        if ("all".equals(mode) || "max".equals(mode)) {
            return calculate(available, mode);
        }
        try {
            int requested = Integer.parseInt(mode);
            if (requested > 0) return calculate(available, mode);
        } catch (NumberFormatException ignored) {
            // Auto and invalid strings fall through to the automatic policy.
        }
        return Math.max(1, Math.min(Math.max(1, sodiumDefault),
                calculate(available, "auto")));
    }

    private static String normalize(String value) {
        return value == null ? "auto" : value.trim().toLowerCase(Locale.ROOT);
    }
}
