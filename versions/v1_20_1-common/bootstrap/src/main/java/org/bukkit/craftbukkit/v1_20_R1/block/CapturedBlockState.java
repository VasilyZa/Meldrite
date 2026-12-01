package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Captured block state facade used by tree and structure generation code. */
public final class CapturedBlockState extends CraftBlockState {
    private final boolean treeBlock;
    public CapturedBlockState(org.bukkit.block.Block block, int flags, boolean treeBlock) {
        super(block, flags);
        this.treeBlock = treeBlock;
    }
    public boolean isTreeBlock() { return treeBlock; }
    public static CapturedBlockState getBlockState(ServerLevel world, BlockPos position, int flags) {
        return new CapturedBlockState(CraftBlock.at(world, position), flags, false);
    }
    public static CapturedBlockState getTreeBlockState(ServerLevel world, BlockPos position, int flags) {
        return new CapturedBlockState(CraftBlock.at(world, position), flags, true);
    }
    public static CapturedBlockState getBlockState(net.minecraft.world.level.LevelAccessor world, BlockPos position, int flags) {
        if (!(world instanceof ServerLevel serverWorld)) throw new IllegalArgumentException("Captured Bukkit block states require a live server world");
        return getBlockState(serverWorld, position, flags);
    }
    public static CapturedBlockState getBlockState(net.minecraft.world.level.Level world, BlockPos position, int flags) {
        if (!(world instanceof ServerLevel serverWorld)) throw new IllegalArgumentException("Captured Bukkit block states require a live server world");
        return getBlockState(serverWorld, position, flags);
    }
    public static CapturedBlockState getTreeBlockState(net.minecraft.world.level.LevelAccessor world, BlockPos position, int flags) {
        if (!(world instanceof ServerLevel serverWorld)) throw new IllegalArgumentException("Captured Bukkit block states require a live server world");
        return getTreeBlockState(serverWorld, position, flags);
    }
    public static CapturedBlockState getTreeBlockState(net.minecraft.world.level.Level world, BlockPos position, int flags) {
        if (!(world instanceof ServerLevel serverWorld)) throw new IllegalArgumentException("Captured Bukkit block states require a live server world");
        return getTreeBlockState(serverWorld, position, flags);
    }
}
