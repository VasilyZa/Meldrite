package org.bukkit.craftbukkit.command;

import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.bukkit.block.Block;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.craftbukkit.util.CraftChatMessage;

/** Bukkit command sender backed by a native command block. */
public class CraftBlockCommandSender extends ServerCommandSender implements BlockCommandSender {
    private final CommandSourceStack block;
    private final BlockEntity tile;
    private final net.minecraft.commands.CommandSource output;

    public CraftBlockCommandSender(CommandSourceStack block, BlockEntity tile) {
        this(block, tile, null);
    }

    public CraftBlockCommandSender(CommandSourceStack block, BlockEntity tile,
            net.minecraft.commands.CommandSource output) {
        this.block = java.util.Objects.requireNonNull(block, "block");
        this.tile = java.util.Objects.requireNonNull(tile, "tile");
        this.output = output;
    }

    public CommandSourceStack getWrapper() { return block; }

    @Override public Block getBlock() {
        if (tile.getLevel() == null) throw new IllegalStateException("Command block is not attached to a world");
        return CraftBlock.at(tile.getLevel(), tile.getBlockPos());
    }

    @Override public void sendMessage(String message) {
        for (net.minecraft.network.chat.Component component : CraftChatMessage.fromString(message)) {
            if (output == null) block.sendSystemMessage(component); else output.sendSystemMessage(component);
        }
    }

    @Override public void sendMessage(String... messages) {
        if (messages != null) for (String message : messages) sendMessage(message);
    }

    @Override public void sendMessage(UUID sender, String message) { sendMessage(message); }
    @Override public void sendMessage(UUID sender, String... messages) { sendMessage(messages); }
    @Override public String getName() { return block.getTextName(); }
    @Override public net.kyori.adventure.text.Component name() {
        return net.kyori.adventure.text.Component.text(block.getDisplayName().getString());
    }
    @Override public boolean isOp() { return true; }
    @Override public void setOp(boolean value) { throw new UnsupportedOperationException("Cannot change operator status of a block"); }
}
