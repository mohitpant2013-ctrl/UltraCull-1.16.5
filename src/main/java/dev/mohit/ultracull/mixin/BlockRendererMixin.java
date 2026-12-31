package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.UltraCullBlockMeshCulling;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shared Sodium 0.1.0 / 0.2.0 per-block mesh-generation hook. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.pipeline.BlockRenderer", remap = false)
public abstract class BlockRendererMixin {
    @Inject(method = "renderModel", at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void ultracull$omitCameraOccludedBlock(BlockRenderView world, BlockState state,
                                                    BlockPos pos, @Coerce Object model,
                                                    @Coerce Object buffers, boolean cull,
                                                    long seed, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (UltraCullBlockMeshCulling.shouldSkipBlock(world, state, pos)) {
                cir.setReturnValue(Boolean.FALSE);
            }
        } catch (RuntimeException | LinkageError compatibilityFailure) {
            // Fail open: an optimization must never crash Sodium's mesh worker.
        }
    }
}
