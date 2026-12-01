package org.bukkit.craftbukkit.v1_20_R1.block;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.block.Container;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage;

public class CraftContainer extends CraftBlockEntityState<BaseContainerBlockEntity> implements Container {
    public CraftContainer(ServerLevel world, BlockPos position, BlockState state,
                          BaseContainerBlockEntity container, boolean useSnapshot) {
        super(world, position, state, container, useSnapshot);
    }

    @Override public org.bukkit.inventory.Inventory getInventory() {
        if (generationRegion != null) {
            generationRegion.getHandle();
            return getSnapshotInventory();
        }
        requireLiveWorld();
        BaseContainerBlockEntity live = isPlaced() && world.getBlockEntity(position) instanceof BaseContainerBlockEntity current
                ? current : snapshot;
        net.minecraft.world.Container inventory = live;
        BlockState currentState = isPlaced() ? world.getBlockState(position) : state;
        if (isPlaced() && live instanceof ChestBlockEntity && currentState.getBlock() instanceof ChestBlock chest) {
            net.minecraft.world.Container combined = ChestBlock.getContainer(chest, currentState, world, position, true);
            if (combined != null) inventory = combined;
        }
        return new CraftInventory(inventory, this);
    }

    @Override public org.bukkit.inventory.Inventory getSnapshotInventory() {
        return new CraftInventory(snapshot, this);
    }

    @Override public boolean isLocked() { return !getLock().isEmpty(); }

    @Override public String getLock() {
        CompoundTag nbt = snapshot.saveWithoutMetadata();
        return nbt.contains("Lock") ? nbt.getString("Lock") : "";
    }

    @Override public void setLock(String key) {
        CompoundTag nbt = snapshot.saveWithoutMetadata();
        if (key == null || key.isEmpty()) nbt.remove("Lock");
        else nbt.putString("Lock", key);
        snapshot.load(nbt);
    }

    @Override public Component customName() {
        net.minecraft.network.chat.Component name = snapshot.getCustomName();
        return name == null ? null : GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(name));
    }

    @Override public void customName(Component customName) {
        snapshot.setCustomName(customName == null ? null
                : net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(customName)));
    }

    @Override public String getCustomName() {
        net.minecraft.network.chat.Component name = snapshot.getCustomName();
        return name == null ? null : CraftChatMessage.fromComponent(name);
    }

    @Override public void setCustomName(String name) {
        snapshot.setCustomName(CraftChatMessage.fromStringOrNull(name));
    }

    @Override public boolean update(boolean force, boolean applyPhysics) {
        if (!super.update(force, applyPhysics)) return false;
        if (!isPlaced() || generationRegion != null) return true;
        if (world.getBlockEntity(position) instanceof BaseContainerBlockEntity live && live.getClass() == tileEntity.getClass()) {
            live.setCustomName(snapshot.getCustomName());
        }
        return true;
    }
}
