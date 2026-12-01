package dev.meldrite.v1201.compat;

import net.minecraft.world.level.block.entity.CommandBlockEntity;

/** The output keeps its original block identity even if that block has been replaced. */
public interface NativeCommandBlockOutput {
    CommandBlockEntity meldrite$commandBlock();
}
