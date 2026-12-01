package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeBlockPopulation;
import dev.meldrite.v1201.compat.NativeChunkPopulationAccess;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
public abstract class ChunkSourcePopulationMixin {
    @Shadow private ChunkHolder getVisibleChunkIfPresent(long position) { throw new AssertionError(); }

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At("RETURN"))
    private void meldrite$populatePublishedChunk(int x, int z, ChunkStatus status, boolean create,
            CallbackInfoReturnable<ChunkAccess> callback) {
        if (!(callback.getReturnValue() instanceof LevelChunk chunk)
                || !chunk.getLevel().getServer().isSameThread()) return;
        int state = ((NativeChunkPopulationAccess) chunk).meldrite$getLegacyPopulationState();
        if (state == NativeBlockPopulation.COMPLETE || state == NativeBlockPopulation.RUNNING) return;
        ChunkHolder holder = getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
        if (holder == null) return;
        var full = holder.getFutureIfPresentUnchecked(ChunkStatus.FULL).getNow(null);
        // Forge can expose currentlyLoading during its load event, before this future
        // completes. Population must wait until synchronous chunk lookup is safe.
        if (full != null && full.left().orElse(null) == chunk) NativeBlockPopulation.populateLegacy(chunk);
    }
}
