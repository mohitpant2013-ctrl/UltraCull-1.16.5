package dev.mohit.ultracull.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

/**
 * Avoids clearing Sodium's primitive face-mask array on every frame.
 *
 * The list size gates every iterator read, and add() overwrites the mask for
 * every slot before making it live again. Object references are still cleared
 * so old GPU graphics-state objects are not retained by the reusable arrays.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList", remap = false)
public abstract class ChunkRenderListMixin {
    @Shadow
    private Object[] stateArray;

    @Shadow
    private int size;

    @Inject(method = "reset", at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void ultracull$clearReferencesWithoutClearingMasks(CallbackInfo ci) {
        Object[] states = this.stateArray;
        int used = this.size;

        // Fail open if Sodium's internals differ from the expected layout.
        if (states == null || used < 0 || used > states.length) {
            return;
        }

        if (used > 0) {
            Arrays.fill(states, 0, used, null);
        }

        this.size = 0;
        ci.cancel();
    }
}
