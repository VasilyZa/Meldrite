package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.DyeColor;

public class CraftShulkerBox extends CraftLootable<ShulkerBoxBlockEntity> implements org.bukkit.block.ShulkerBox {
    public CraftShulkerBox(ServerLevel world, BlockPos pos, BlockState state, ShulkerBoxBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public DyeColor getColor() { var color = getSnapshot().getColor(); return color == null ? null : DyeColor.getByWoolData((byte) color.getId()); }
    private void setOpen(boolean value) {
        requirePlaced(); var tile = liveTile();
        var access = (dev.meldrite.v1201.compat.NativeShulkerLid) tile;
        if (access.meldrite$isOpen() == value) return;
        access.meldrite$setOpen(value);
        world.blockEvent(position, tile.getBlockState().getBlock(), 1, tile.openCount + (value ? 1 : 0));
        world.playSound(null, position, value ? net.minecraft.sounds.SoundEvents.SHULKER_BOX_OPEN : net.minecraft.sounds.SoundEvents.SHULKER_BOX_CLOSE,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.5f, world.random.nextFloat() * 0.1f + 0.9f);
    }
    @Override public void open() { setOpen(true); }
    @Override public void close() { setOpen(false); }
    @Override public boolean isOpen() { return ((dev.meldrite.v1201.compat.NativeShulkerLid) liveTile()).meldrite$isOpen(); }
}
