package dev.meldrite.v1201.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public interface NativeViewerState {
    boolean meldrite$isOpen();
    void meldrite$setOpen(Level world, BlockPos position, BlockState state, boolean value);
}
