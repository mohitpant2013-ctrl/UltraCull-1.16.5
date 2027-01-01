package dev.mohit.ultracull;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Optional workaround for precision artifacts caused by Sodium's compact
 * chunk vertex format. Sodium 1.16.3-0.1.0 and 1.16.5-0.2.0 expose the same
 * public options shape: SodiumClientMod.options().advanced.useCompactVertexFormat.
 *
 * When enabled, this switches only the in-memory Sodium option before its
 * world renderer selects a chunk vertex format. The user-facing Sodium config
 * file is not modified.
 */
public final class VertexPrecisionPolicy {
    private static volatile boolean forceFullPrecision;
    private static volatile boolean hookApplied;
    private static volatile String status = "Sodium default";

    private VertexPrecisionPolicy() {
    }

    public static void configure(boolean enabled) {
        forceFullPrecision = enabled;
        hookApplied = false;
        status = enabled ? "waiting for Sodium renderer" : "Sodium default";
    }

    /** Called at the head of SodiumWorldRenderer.initRenderer(). */
    public static void applyBeforeRendererInit() {
        if (!forceFullPrecision) {
            hookApplied = false;
            status = "Sodium default";
            return;
        }

        try {
            ClassLoader loader = VertexPrecisionPolicy.class.getClassLoader();
            Class<?> sodiumClientMod = Class.forName(
                    "me.jellysquid.mods.sodium.client.SodiumClientMod", true, loader);
            Method optionsMethod = sodiumClientMod.getMethod("options");
            Object options = optionsMethod.invoke(null);

            Field advancedField = options.getClass().getField("advanced");
            Object advanced = advancedField.get(options);
            if (advanced == null) {
                throw new IllegalStateException("Sodium advanced options are unavailable");
            }

            Field compactField = advanced.getClass().getField("useCompactVertexFormat");
            compactField.setBoolean(advanced, false);

            hookApplied = true;
            status = "full precision active";
            System.out.println("[UltraCull] Full-precision Sodium chunk vertices enabled; "
                    + "compact position/UV encoding disabled for this runtime.");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            hookApplied = false;
            status = "requested, but Sodium hook unavailable";
            System.err.println("[UltraCull] Could not enable full-precision Sodium chunk vertices; "
                    + "leaving Sodium's current format unchanged. " + error.getMessage());
        }
    }

    public static boolean isEnabled() {
        return forceFullPrecision;
    }

    public static boolean isHookApplied() {
        return hookApplied;
    }

    public static String getStatus() {
        return status;
    }
}
