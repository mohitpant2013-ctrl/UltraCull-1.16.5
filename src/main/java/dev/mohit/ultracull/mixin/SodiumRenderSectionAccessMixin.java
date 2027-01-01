package dev.mohit.ultracull.mixin;

import dev.mohit.ultracull.SodiumRenderSectionAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Adds direct, allocation-free chunk-coordinate access to Sodium's RenderSection. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.RenderSection", remap = false)
public interface SodiumRenderSectionAccessMixin extends SodiumRenderSectionAccess {
    @Override
    @Invoker(value = "getChunkX", remap = false)
    int ultracull$getChunkX();

    @Override
    @Invoker(value = "getChunkZ", remap = false)
    int ultracull$getChunkZ();
}
