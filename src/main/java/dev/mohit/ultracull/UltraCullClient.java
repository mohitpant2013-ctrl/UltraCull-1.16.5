package dev.mohit.ultracull;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.LiteralText;
import org.lwjgl.glfw.GLFW;

public final class UltraCullClient implements ClientModInitializer {
    private static KeyBinding toggleKey;
    private static KeyBinding qualityKey;
    private static KeyBinding hudKey;
    private static KeyBinding blockMeshKey;
    private static KeyBinding progressiveUploadsKey;
    private static KeyBinding verticalWindowKey;
    private static KeyBinding horizontalRenderKey;
    private static boolean hudVisible;

    @Override
    public void onInitializeClient() {
        // Load policies before Sodium creates its worker pool or world renderer.
        ChunkWorkerPolicy.load();

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O,
                "category.ultracull"));
        qualityKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.quality", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_P,
                "category.ultracull"));
        hudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H,
                "category.ultracull"));
        blockMeshKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.block_mesh", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B,
                "category.ultracull"));
        progressiveUploadsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.progressive_uploads", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U,
                "category.ultracull"));
        verticalWindowKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.vertical_window", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V,
                "category.ultracull"));
        horizontalRenderKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ultracull.horizontal_render", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G,
                "category.ultracull"));

        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            UltraCullCullingEngine.invalidateVisibilityCache();
            UltraCullBlockMeshCulling.invalidateVisibility();
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            UltraCullCullingEngine.invalidateVisibilityCache();
            // An unloaded occluder may have been hiding blocks in another section.
            UltraCullBlockMeshCulling.invalidateVisibility();
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                UltraCullCullingEngine.setEnabled(!UltraCullCullingEngine.isEnabled());
                sendMessage(client, "UltraCull section culling: "
                        + (UltraCullCullingEngine.isEnabled() ? "ON" : "OFF"));
            }
            while (qualityKey.wasPressed()) {
                UltraCullCullingEngine.Quality quality = UltraCullCullingEngine.cycleQuality();
                UltraCullBlockMeshCulling.invalidateVisibility();
                sendMessage(client, "UltraCull quality: " + quality.label);
            }
            while (hudKey.wasPressed()) {
                hudVisible = !hudVisible;
                sendMessage(client, "UltraCull HUD: " + (hudVisible ? "ON" : "OFF"));
            }
            while (blockMeshKey.wasPressed()) {
                UltraCullBlockMeshCulling.setEnabled(!UltraCullBlockMeshCulling.isEnabled());
                sendMessage(client, "UltraCull per-block mesh culling: "
                        + (UltraCullBlockMeshCulling.isEnabled() ? "ON (experimental)" : "OFF"));
            }
            while (progressiveUploadsKey.wasPressed()) {
                ProgressiveChunkUploads.setEnabled(!ProgressiveChunkUploads.isEnabled());
                sendMessage(client, "Progressive chunk mesh uploads: "
                        + (ProgressiveChunkUploads.isEnabled()
                        ? "ON (max " + ProgressiveChunkUploads.MAX_UPLOADS_PER_FRAME + "/frame)"
                        : "OFF"));
            }
            while (verticalWindowKey.wasPressed()) {
                boolean active = VerticalSectionRenderer.toggleEnabled();
                sendMessage(client, "Vertical section window: "
                        + (active ? "ON (" + VerticalSectionRenderer.getWindowSections()
                        + "/16 sections)" : "OFF (full vertical rendering)"));
            }
            while (horizontalRenderKey.wasPressed()) {
                boolean active = HorizontalRenderLimiter.toggleEnabled();
                sendMessage(client, "Horizontal chunk cap: "
                        + (active ? "ON (" + HorizontalRenderLimiter.getRadiusChunks()
                        + " chunks)" : "OFF (full configured view distance)"));
            }
        });

        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!hudVisible || client.world == null || client.player == null) {
                return;
            }

            int y = 7;
            y = drawLine(client, matrices, "UltraCull section: "
                    + (UltraCullCullingEngine.isEnabled() ? "ON" : "OFF")
                    + " | quality: " + UltraCullCullingEngine.getQuality().label, y);
            y = drawLine(client, matrices, "Sections: "
                    + UltraCullCullingEngine.getSectionsCulledThisFrame() + " culled / "
                    + UltraCullCullingEngine.getSectionsTestedThisFrame() + " tested / "
                    + UltraCullCullingEngine.getSectionsConsideredThisFrame() + " seen", y);
            y = drawLine(client, matrices, "Section rays: "
                    + UltraCullCullingEngine.getRaycastsThisFrame() + " / "
                    + UltraCullCullingEngine.getQuality().rayBudget
                    + " | cache: " + UltraCullCullingEngine.getCacheSize()
                    + "/" + UltraCullCullingEngine.getCacheCapacity(), y);
            y = drawLine(client, matrices, "Cache hits/misses: "
                    + UltraCullCullingEngine.getCacheHitsThisFrame() + "/"
                    + UltraCullCullingEngine.getCacheMissesThisFrame()
                    + " | time skips: " + UltraCullCullingEngine.getSectionsSkippedByTimeBudgetThisFrame()
                    + " | CPU cap: " + UltraCullCullingEngine.getFrameBudgetMillis() + " ms", y);
            y = drawLine(client, matrices, "Block mesh: "
                    + (UltraCullBlockMeshCulling.isEnabled() ? "ON" : "OFF")
                    + " | skipped: " + UltraCullBlockMeshCulling.getBlocksSkipped()
                    + " / tested: " + UltraCullBlockMeshCulling.getBlocksTested(), y);
            y = drawLine(client, matrices, "Block rays: " + UltraCullBlockMeshCulling.getRaysCast()
                    + " | pending restore sections: "
                    + UltraCullBlockMeshCulling.getPendingRestoreSections()
                    + " | rebuild queue: " + UltraCullBlockMeshCulling.getPendingRebuilds(), y);
            y = drawLine(client, matrices, "Sodium workers: "
                    + (ChunkWorkerPolicy.isSodiumHookApplied()
                    ? ChunkWorkerPolicy.getAppliedWorkerCount() + "/" + ChunkWorkerPolicy.getAvailableProcessors()
                    : "hook unavailable")
                    + " | mode: " + ChunkWorkerPolicy.getMode(), y);
            y = drawLine(client, matrices, "Horizontal cap: "
                    + (HorizontalRenderLimiter.isEnabled()
                    ? "ON (" + HorizontalRenderLimiter.getRadiusChunks() + " chunks)"
                    : "OFF/full") + " | skipped: "
                    + HorizontalRenderLimiter.getSkippedThisFrame() + " | G: toggle", y);
            y = drawLine(client, matrices, "Vertical render: "
                    + (VerticalSectionRenderer.isEnabled()
                    ? "ON [" + VerticalSectionRenderer.getMinSection() + "-"
                    + VerticalSectionRenderer.getMaxSection() + "]"
                    : "OFF/full") + " | skipped: "
                    + VerticalSectionRenderer.getSkippedThisFrame() + " | V: toggle", y);
            y = drawLine(client, matrices, "Chunk uploads: "
                    + (ProgressiveChunkUploads.isEnabled()
                    ? "progressive ON (" + ProgressiveChunkUploads.MAX_UPLOADS_PER_FRAME + "/frame)"
                    : "progressive OFF") + " | U: toggle", y);
            y = drawLine(client, matrices, "Chunk vertices: "
                    + VertexPrecisionPolicy.getStatus(), y);
            y = drawLine(client, matrices, "Budget fallbacks: "
                    + UltraCullBlockMeshCulling.getBudgetFallbacks()
                    + " | B: block mesh  O: section  P: quality  H: HUD", y);
        });
    }

    private static void sendMessage(MinecraftClient client, String message) {
        if (client.player != null) {
            client.player.sendMessage(new LiteralText(message), false);
        }
    }

    private static int drawLine(MinecraftClient client,
                                net.minecraft.client.util.math.MatrixStack matrices,
                                String text, int y) {
        client.textRenderer.drawWithShadow(matrices, text, 6.0F, (float) y, 0xFFFFFF);
        return y + 10;
    }
}
