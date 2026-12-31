package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.UltraCullBlockMeshCulling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opens/closes a bounded per-section ray budget on Sodium's mesh worker thread. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.tasks.ChunkRenderRebuildTask", remap = false)
public abstract class ChunkRenderRebuildTaskMixin {
    @Inject(method = "performBuild", at = @At("HEAD"), remap = false, require = 0)
    private void ultracull$beginBlockMeshBudget(CallbackInfoReturnable<?> cir) {
        UltraCullBlockMeshCulling.beginBuild();
    }

    @Inject(method = "performBuild", at = @At("RETURN"), remap = false, require = 0)
    private void ultracull$endBlockMeshBudget(CallbackInfoReturnable<?> cir) {
        UltraCullBlockMeshCulling.endBuild();
    }
    @Inject(method = "performBuild", at = @At("THROW"), remap = false, require = 0)
    private void ultracull$cleanupAfterFailedBuild(CallbackInfo ci) {
        UltraCullBlockMeshCulling.endBuild();
    }
}
