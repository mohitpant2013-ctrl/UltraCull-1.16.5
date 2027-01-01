package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.ProgressiveChunkUploads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.Iterator;

/**
 * Limits only Sodium's non-blocking completed-mesh upload queue.
 * Important/nearby rebuild futures use a separate path and remain untouched.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuilder", remap = false)
public abstract class ChunkBuilderMixin {
    @ModifyArg(
            method = "performPendingUploads",
            at = @At(
                    value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderBackend;upload(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Ljava/util/Iterator;)V",
                    remap = false),
            index = 1,
            require = 0,
            remap = false)
    private Iterator<?> ultracull$spreadCompletedUploadsAcrossFrames(Iterator<?> completedUploads) {
        return ProgressiveChunkUploads.limit(completedUploads);
    }
}
