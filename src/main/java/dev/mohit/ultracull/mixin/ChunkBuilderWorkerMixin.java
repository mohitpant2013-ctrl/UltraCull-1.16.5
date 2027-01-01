package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.ChunkWorkerPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caps Sodium's existing chunk mesh worker pool instead of adding a competing pool.
 * The method exists in the supported 1.16.x Sodium worker implementations.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuilder", remap = false)
public abstract class ChunkBuilderWorkerMixin {
    @Inject(method = "getOptimalThreadCount", at = @At("RETURN"),
            cancellable = true, remap = false, require = 0)
    private static void ultracull$applyWorkerPolicy(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ChunkWorkerPolicy.constrainSodiumWorkerCount(cir.getReturnValueI()));
    }
}
