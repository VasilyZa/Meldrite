package org.bukkit.craftbukkit.v1_20_R1.block;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage;

public abstract class CraftNameableBlockEntityState<T extends BlockEntity & Nameable>
        extends CraftBlockEntityState<T> implements org.bukkit.Nameable {
    protected CraftNameableBlockEntityState(ServerLevel world, BlockPos position, BlockState state, T tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    protected abstract void setNativeCustomName(net.minecraft.network.chat.Component name);
    protected abstract void setLiveCustomName(T tile, net.minecraft.network.chat.Component name);

    @Override public Component customName() {
        net.minecraft.network.chat.Component name = snapshot.getCustomName();
        return name == null ? null : GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(name));
    }

    @Override public void customName(Component name) {
        setNativeCustomName(name == null ? null : net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(name)));
    }

    @Override public String getCustomName() {
        net.minecraft.network.chat.Component name = snapshot.getCustomName();
        return name == null ? null : CraftChatMessage.fromComponent(name);
    }

    @Override public void setCustomName(String name) { setNativeCustomName(CraftChatMessage.fromStringOrNull(name)); }

    @SuppressWarnings("unchecked")
    @Override public boolean update(boolean force, boolean applyPhysics) {
        if (!super.update(force, applyPhysics)) return false;
        if (!isPlaced() || generationRegion != null) return true;
        BlockEntity live = world.getBlockEntity(position);
        if (live != null && live.getClass() == tileEntity.getClass()) setLiveCustomName((T) live, snapshot.getCustomName());
        return true;
    }
}
