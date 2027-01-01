package dev.mohit.ultracull;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Properties;

/** Loads UltraCull's Sodium worker, vertical-render and vertex-precision settings. */
public final class ChunkWorkerPolicy {
    private static final String CONFIG_NAME = "ultracull.properties";
    private static volatile int workerLimit = WorkerCountMath.calculate(
            Runtime.getRuntime().availableProcessors(), "auto");
    private static volatile int availableProcessors = Math.max(1, Runtime.getRuntime().availableProcessors());
    private static volatile String mode = "auto";
    private static volatile boolean sodiumHookApplied;

    private ChunkWorkerPolicy() {
    }

    public static void load() {
        availableProcessors = Math.max(1, Runtime.getRuntime().availableProcessors());
        Path config = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_NAME);
        Properties properties = new Properties();

        try {
            Files.createDirectories(config.getParent());
            if (Files.notExists(config)) {
                String template = "# Sodium chunk mesh worker threads for UltraCull.\n"
                        + "# auto = reserve one logical processor for the Minecraft client (default)\n"
                        + "# all = use Sodium's full available-processor count\n"
                        + "# Or set a fixed positive integer, for example: chunk_workers=3\n"
                        + "chunk_workers=auto\n\n"
                        + "# Optional vertical section render window (client render only).\n"
                        + "# false = render the full vertical world (default); true = render a moving vertical band.\n"
                        + "# The default band is 8 of 16 vertical sections (128 blocks). Press V to toggle in-game.\n"
                        + "vertical_rendering=false\n"
                        + "vertical_render_sections=8\n\n"
                        + "# Use full-precision Sodium chunk vertices to reduce compact-format precision artifacts.\n"
                        + "# Can reduce FPS slightly and use more GPU memory/bandwidth; restart after changing.\n"
                        + "high_precision_vertices=false\n";
                try {
                    Files.write(config, template.getBytes(StandardCharsets.UTF_8),
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (java.nio.file.FileAlreadyExistsException ignored) {
                    // Another initialization path created the file first.
                }
            }

            try (Reader reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException error) {
            System.err.println("[UltraCull] Could not read " + config
                    + "; using automatic worker count and default rendering settings. "
                    + error.getMessage());
        }

        String requested = properties.getProperty("chunk_workers", "auto");
        mode = requested == null ? "auto" : requested.trim().toLowerCase(Locale.ROOT);
        workerLimit = WorkerCountMath.calculate(availableProcessors, mode);

        boolean verticalEnabled = Boolean.parseBoolean(
                properties.getProperty("vertical_rendering", "false").trim());
        int verticalSections = parseVerticalSections(
                properties.getProperty("vertical_render_sections", "8"));
        VerticalSectionRenderer.configureFromConfig(verticalEnabled, verticalSections);

        boolean fullPrecisionVertices = Boolean.parseBoolean(
                properties.getProperty("high_precision_vertices", "false").trim());
        VertexPrecisionPolicy.configure(fullPrecisionVertices);

        System.out.println("[UltraCull] Sodium chunk workers: " + workerLimit + "/"
                + availableProcessors + " (chunk_workers=" + mode + ")");
        System.out.println("[UltraCull] Vertical render window: "
                + (verticalEnabled ? "ON" : "OFF") + " (" + verticalSections + "/16 sections)");
        System.out.println("[UltraCull] Full-precision Sodium chunk vertices: "
                + (fullPrecisionVertices ? "requested" : "OFF (Sodium default)"));
    }

    private static int parseVerticalSections(String value) {
        try {
            return VerticalSectionWindowMath.clampWindowSections(Integer.parseInt(value.trim()));
        } catch (RuntimeException invalid) {
            return 8;
        }
    }

    /** Called by the optional Sodium ChunkBuilder Mixin when the pool is constructed. */
    public static int constrainSodiumWorkerCount(int sodiumDefault) {
        sodiumHookApplied = true;
        return Math.max(1, Math.min(Math.max(1, sodiumDefault), workerLimit));
    }

    public static int getWorkerLimit() {
        return workerLimit;
    }

    public static int getAvailableProcessors() {
        return availableProcessors;
    }

    public static String getMode() {
        return mode;
    }

    public static boolean isSodiumHookApplied() {
        return sodiumHookApplied;
    }
}
