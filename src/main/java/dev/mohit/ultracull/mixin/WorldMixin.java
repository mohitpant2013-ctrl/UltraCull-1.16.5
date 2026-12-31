package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.UltraCullCullingEngine;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "onBlockChanged", at = @At("HEAD"))
    private void ultracull$invalidateWhenBlocksChange(BlockPos pos, BlockState oldState,
                                                       BlockState newState, CallbackInfo ci) {
        if (((World) (Object) this).isClient()) {
            UltraCullCullingEngine.invalidateVisibilityCache();
            dev.mohit.ultracull.UltraCullBlockMeshCulling.invalidateVisibility();
        }
    }
}
