package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.SodiumChunkRenderListIteratorAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Avoids empty batch construction and empty GPU buffer uploads in Sodium's
 * multi-draw backend. Region cleanup has already run before this hook.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.backends.multidraw.MultidrawChunkRenderBackend", remap = false)
public abstract class MultidrawChunkRenderBackendMixin {
    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/chunk/region/ChunkRegionManager;cleanup()V",
                    shift = At.Shift.AFTER,
                    remap = false),
            cancellable = true,
            remap = false,
            require = 0)
    private void ultracull$skipEmptyLayerBatchWork(@Coerce Object commandList,
                                                   @Coerce Object renders,
                                                   @Coerce Object camera,
                                                   CallbackInfo ci) {
        // Fail open on alternate Sodium implementations without our interface bridge.
        if (renders instanceof SodiumChunkRenderListIteratorAccess
                && !((SodiumChunkRenderListIteratorAccess) renders).ultracull$hasNext()) {
            ci.cancel();
        }
    }
}
