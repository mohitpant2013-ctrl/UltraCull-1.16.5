package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.VertexPrecisionPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies UltraCull's optional vertex-precision override immediately before
 * Sodium chooses and allocates its chunk vertex format.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
public abstract class SodiumWorldRendererMixin {
    @Inject(method = "initRenderer", at = @At("HEAD"), remap = false, require = 0)
    private void ultracull$applyChunkVertexPrecisionPolicy(CallbackInfo ci) {
        VertexPrecisionPolicy.applyBeforeRendererInit();
    }
}
