package org.bukkit.craftbukkit.command;

import net.minecraft.commands.CommandSourceStack;
import org.bukkit.command.CommandSender;

/** Bukkit command identity for a native entity that is not itself a Player. */
public final class CraftEntityCommandSender extends ServerCommandSender {
    private final CommandSourceStack source;
    private final net.minecraft.commands.CommandSource output;

    public CraftEntityCommandSender(CommandSourceStack source) {
        this(source, null);
    }

    /** Projects an output owner without changing an /execute command's source context. */
    public CraftEntityCommandSender(CommandSourceStack source, net.minecraft.commands.CommandSource output) {
        this.source = java.util.Objects.requireNonNull(source, "source");
        this.output = output;
    }

    public CommandSourceStack getHandle() { return source; }
    @Override public void sendMessage(String message) {
        for (net.minecraft.network.chat.Component line : org.bukkit.craftbukkit.util.CraftChatMessage.fromString(message)) {
            if (output == null) source.sendSystemMessage(line); else output.sendSystemMessage(line);
        }
    }
    @Override public void sendMessage(String... messages) { if (messages != null) for (String message : messages) sendMessage(message); }
    @Override public String getName() { return source.getTextName(); }
    @Override public net.kyori.adventure.text.Component name() { return net.kyori.adventure.text.Component.text(source.getDisplayName().getString()); }
    @Override public boolean isOp() { return source.hasPermission(2); }
    @Override public void setOp(boolean value) { throw new UnsupportedOperationException("Cannot change operator status of a native entity"); }
    @Override public boolean hasPermission(String name) { return source.hasPermission(2); }
    @Override public boolean hasPermission(org.bukkit.permissions.Permission permission) { return source.hasPermission(2); }
    @Override public CommandSender.Spigot spigot() { return super.spigot(); }
}
