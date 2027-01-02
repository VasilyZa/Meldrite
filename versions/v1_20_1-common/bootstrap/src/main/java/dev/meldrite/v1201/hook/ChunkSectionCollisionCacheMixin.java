package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeBlockStateCacheAccess;
import dev.meldrite.v1201.perf.SectionCollisionData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Paper's derived section metadata. Fabric keeps its native per-state collision traversal. */
@Mixin(LevelChunkSection.class)
public abstract class ChunkSectionCollisionCacheMixin {
    @Shadow @Final private PalettedContainer<BlockState> states;
    @Shadow private short nonEmptyBlockCount;

    protected int specialCollidingBlocks;
    private long[] knownBlockCollisionData;
    @Unique private long meldrite$uniformCollisionWord;

    public final synchronized boolean hasSpecialCollidingBlocks() { return specialCollidingBlocks != 0; }

    @Unique private static long meldrite$extractKnownBlockInfo(int blockIndex, long value) {
        return (value >>> ((blockIndex & 31) << 1)) & 3L;
    }

    public final synchronized long getKnownBlockInfo(int blockIndex) {
        return meldrite$extractKnownBlockInfo(blockIndex, knownBlockCollisionData == null
                ? meldrite$uniformCollisionWord : knownBlockCollisionData[blockIndex >>> 5]);
    }

    public final synchronized long getKnownBlockInfoHorizontalRaw(int localY, int localZ) {
        return knownBlockCollisionData == null ? meldrite$uniformCollisionWord : knownBlockCollisionData[((localZ << 4) | (localY << 8)) >>> 5];
    }

    @Inject(method = "recalcBlockCounts", at = @At("RETURN"))
    private synchronized void meldrite$rebuildCollisionData(CallbackInfo callback) {
        specialCollidingBlocks = 0;
        if (nonEmptyBlockCount == 0) {
            knownBlockCollisionData = null;
            meldrite$uniformCollisionWord = 0;
            return;
        }
        int uniform = SectionCollisionData.uniform(states);
        if (uniform >= 0) {
            knownBlockCollisionData = null;
            meldrite$uniformCollisionWord = 0x5555555555555555L * (uniform & 3);
            specialCollidingBlocks = (uniform & 4) != 0 ? 4096 : 0;
            return;
        }
        // Both the scalar and palette paths overwrite every word, including newly empty lanes.
        if (knownBlockCollisionData == null || knownBlockCollisionData.length != 128) {
            knownBlockCollisionData = new long[128];
        }
        specialCollidingBlocks = SectionCollisionData.rebuild(states, knownBlockCollisionData);
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
    private void meldrite$updateCollisionData(int x, int y, int z, BlockState state, boolean lock,
                                             CallbackInfoReturnable<BlockState> callback) {
        updateKnownBlockInfo(x | (z << 4) | (y << 8), callback.getReturnValue(), state);
    }

    public synchronized void updateKnownBlockInfo(int blockIndex, BlockState from, BlockState to) {
        if (from != to) {
            if (meldrite$isSpecial(from)) --specialCollidingBlocks;
            if (meldrite$isSpecial(to)) ++specialCollidingBlocks;
        }
        if (nonEmptyBlockCount == 0) {
            knownBlockCollisionData = null;
            meldrite$uniformCollisionWord = 0;
            return;
        }
        if (knownBlockCollisionData == null) {
            if (((NativeBlockStateCacheAccess) to).getBlockCollisionBehavior() == (meldrite$uniformCollisionWord & 3)) return;
            knownBlockCollisionData = new long[128];
            java.util.Arrays.fill(knownBlockCollisionData, meldrite$uniformCollisionWord);
        }
        meldrite$setKnownBlockInfo(blockIndex, to);
    }

    @Unique private void meldrite$setKnownBlockInfo(int blockIndex, BlockState state) {
        int arrayIndex = blockIndex >>> 5;
        int shift = (blockIndex & 31) << 1;
        long previous = knownBlockCollisionData[arrayIndex];
        long updated = (previous & ~(3L << shift))
                | (((NativeBlockStateCacheAccess) state).getBlockCollisionBehavior() << shift);
        if (updated != previous) knownBlockCollisionData[arrayIndex] = updated;
    }

    @Unique private static boolean meldrite$isSpecial(BlockState state) {
        return state.hasLargeCollisionShape() || state.is(Blocks.MOVING_PISTON);
    }
}
