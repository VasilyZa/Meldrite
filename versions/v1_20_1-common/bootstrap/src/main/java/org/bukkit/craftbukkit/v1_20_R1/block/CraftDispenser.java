package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftDispenser extends CraftLootable<DispenserBlockEntity> implements org.bukkit.block.Dispenser {
    public CraftDispenser(ServerLevel world, BlockPos pos, BlockState state, DispenserBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public org.bukkit.projectiles.BlockProjectileSource getBlockProjectileSource() {
        return world.getBlockEntity(position) instanceof DispenserBlockEntity dispenser && !(dispenser instanceof net.minecraft.world.level.block.entity.DropperBlockEntity)
                ? new org.bukkit.craftbukkit.v1_20_R1.projectiles.CraftBlockProjectileSource(dispenser) : null;
    }
    @Override public boolean dispense() {
        requirePlaced();
        if (!(world.getBlockState(position).getBlock() instanceof DispenserBlock block)
                || block instanceof net.minecraft.world.level.block.DropperBlock) return false;
        block.dispenseFrom(world, position); return true;
    }
}
