package dev.mohit.ultracull;

/** Pure worker-count policy; kept free of Fabric/Minecraft dependencies for regression tests. */
public final class WorkerCountMath {
    private WorkerCountMath() {
    }

    public static int calculate(int availableProcessors, String requestedMode) {
        int available = Math.max(1, availableProcessors);
        String mode = requestedMode == null ? "auto" : requestedMode.trim().toLowerCase();

        if ("all".equals(mode) || "max".equals(mode)) {
            return available;
        }

        if ("auto".equals(mode) || mode.isEmpty()) {
            // Leave at least one logical processor available to the client/render thread.
            return Math.max(1, available - 1);
        }

        try {
            int requested = Integer.parseInt(mode);
            if (requested < 1) {
                return Math.max(1, available - 1);
            }
            return Math.min(requested, available);
        } catch (NumberFormatException invalidMode) {
            return Math.max(1, available - 1);
        }
    }
}
