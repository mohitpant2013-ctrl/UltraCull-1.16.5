package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.SodiumChunkRenderListIteratorAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Adds a zero-reflection access bridge for checking Sodium's draw-list iterator. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderListIterator", remap = false)
public interface ChunkRenderListIteratorMixin extends SodiumChunkRenderListIteratorAccess {
    @Override
    @Invoker(value = "hasNext", remap = false)
    boolean ultracull$hasNext();
}
