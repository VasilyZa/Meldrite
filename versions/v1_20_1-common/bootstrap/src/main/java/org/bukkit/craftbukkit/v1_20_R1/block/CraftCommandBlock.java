package org.bukkit.craftbukkit.v1_20_R1.block;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage;

public class CraftCommandBlock extends CraftBlockEntityState<CommandBlockEntity> implements org.bukkit.block.CommandBlock {
    public CraftCommandBlock(ServerLevel world, BlockPos pos, BlockState state, CommandBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    public net.minecraft.world.level.BaseCommandBlock getCommandBlockHandle() { return snapshot.getCommandBlock(); }
    @Override public String getCommand() { return getCommandBlockHandle().getCommand(); }
    @Override public void setCommand(String command) { getCommandBlockHandle().setCommand(command == null ? "" : command); }
    @Override public String getName() { return CraftChatMessage.fromComponent(getCommandBlockHandle().getName()); }
    @Override public void setName(String name) { getCommandBlockHandle().setName(CraftChatMessage.fromStringOrNull(name == null ? "@" : name)); }
    @Override public Component name() { return GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(getCommandBlockHandle().getName())); }
    @Override public void name(Component name) { getCommandBlockHandle().setName(name == null ? net.minecraft.network.chat.Component.literal("@") : net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(name))); }
    @Override public Component lastOutput() { var output = getCommandBlockHandle().getLastOutput(); return output == null ? Component.empty() : GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(output)); }
    @Override public void lastOutput(Component value) { getCommandBlockHandle().setLastOutput(value == null ? null : net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(value))); }
    @Override public int getSuccessCount() { return getCommandBlockHandle().getSuccessCount(); }
    @Override public void setSuccessCount(int value) { getCommandBlockHandle().setSuccessCount(value); }
}
