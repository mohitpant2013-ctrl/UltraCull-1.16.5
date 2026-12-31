package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.UltraCullBlockMeshCulling;
import dev.mohit.ultracull.UltraCullCullingEngine;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sodium 1.16.5 compatibility bridge for the two old render-manager entrypoints. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderManager", remap = false)
public abstract class ChunkRenderManagerMixin {

    @Inject(method = "updateGraph", at = @At("HEAD"), remap = false, require = 0)
    private void ultracull$beginFrameSodium010(Camera camera, @Coerce Object frustum,
                                               int frame, boolean spectator, CallbackInfo ci) {
        UltraCullCullingEngine.beginFrame(camera);
        UltraCullBlockMeshCulling.beginFrame(camera);
    }

    @Inject(method = "update", at = @At("HEAD"), remap = false, require = 0)
    private void ultracull$beginFrameSodium020(Camera camera, @Coerce Object frustum,
                                                int frame, boolean spectator, CallbackInfo ci) {
        UltraCullCullingEngine.beginFrame(camera);
        UltraCullBlockMeshCulling.beginFrame(camera);
    }

    @Inject(method = "updateGraph", at = @At("TAIL"), remap = false, require = 0)
    private void ultracull$refreshMeshesSodium010(Camera camera, @Coerce Object frustum,
                                                   int frame, boolean spectator, CallbackInfo ci) {
        UltraCullBlockMeshCulling.onManagerUpdated(this, camera);
    }

    @Inject(method = "update", at = @At("TAIL"), remap = false, require = 0)
    private void ultracull$refreshMeshesSodium020(Camera camera, @Coerce Object frustum,
                                                   int frame, boolean spectator, CallbackInfo ci) {
        UltraCullBlockMeshCulling.onManagerUpdated(this, camera);
    }

    @Inject(method = "addChunkToRenderLists", at = @At("HEAD"), cancellable = true,
            remap = false, require = 1)
    private void ultracull$skipFullyOccludedSection(@Coerce Object render, CallbackInfo ci) {
        if (UltraCullCullingEngine.shouldCull(render)) {
            ci.cancel();
        }
    }
}
