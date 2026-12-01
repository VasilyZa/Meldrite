package org.bukkit.craftbukkit.command;

import com.google.common.base.Joiner;
import com.google.common.base.Preconditions;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.bukkit.Location;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.ProxiedCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.command.defaults.BukkitCommand;

/** Bridges one Brigadier vanilla node into the Bukkit command map. */
public final class VanillaCommandWrapper extends BukkitCommand {
    private final Commands dispatcher;
    public final CommandNode<CommandSourceStack> vanillaCommand;

    public VanillaCommandWrapper(Commands dispatcher, CommandNode<CommandSourceStack> vanillaCommand) {
        super(vanillaCommand.getName(), "A Mojang provided command.", vanillaCommand.getUsageText(), Collections.emptyList());
        this.dispatcher = Preconditions.checkNotNull(dispatcher);
        this.vanillaCommand = Preconditions.checkNotNull(vanillaCommand);
        setPermission(getPermission(vanillaCommand));
    }

    @Override public boolean execute(CommandSender sender, String commandLabel, String[] args) {
        CommandSourceStack source = getListener(sender);
        if (!source.getServer().isSameThread()) throw new IllegalStateException("ASYNC_COMMAND_DISPATCH");
        if (!testPermission(sender)) return true;
        dispatcher.performPrefixedCommand(source, toDispatcher(args, vanillaCommand.getName()));
        return true;
    }

    @Override public boolean testPermissionSilent(CommandSender sender) {
        return vanillaCommand.canUse(getListener(sender));
    }

    @Override public List<String> tabComplete(CommandSender sender, String alias, String[] args, Location location) {
        Preconditions.checkNotNull(sender, "Sender cannot be null");
        Preconditions.checkNotNull(args, "Arguments cannot be null");
        String input = toDispatcher(args, getName());
        ParseResults<CommandSourceStack> parsed = dispatcher.getDispatcher().parse(input, getListener(sender));
        List<String> result = new ArrayList<>();
        dispatcher.getDispatcher().getCompletionSuggestions(parsed).join().getList().forEach(s -> result.add(s.getText()));
        return result;
    }

    public static CommandSourceStack getListener(CommandSender sender) {
        if (sender instanceof ProxiedNativeCommandSender proxied) return proxied.getHandle();
        if (sender instanceof CraftEntityCommandSender entity) return entity.getHandle();
        if (sender instanceof org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity entity) return entity.getHandle().createCommandSourceStack();
        if (sender instanceof BlockCommandSender block && block instanceof CraftBlockCommandSender craft) return craft.getWrapper();
        if (sender instanceof RemoteConsoleCommandSender remote && remote instanceof CraftRemoteConsoleCommandSender craft) return craft.getListener();
        if (sender instanceof ConsoleCommandSender && sender.getServer() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftServer craft) {
            return craft.getServer().createCommandSourceStack();
        }
        throw new IllegalArgumentException("Cannot make " + sender + " a vanilla command source");
    }

    public static String getPermission(CommandNode<CommandSourceStack> node) {
        String name = node.getRedirect() == null ? node.getName() : node.getRedirect().getName();
        return "minecraft.command." + stripDefaultNamespace(name);
    }

    private static String stripDefaultNamespace(String name) {
        return name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
    }

    private static String toDispatcher(String[] args, String name) {
        return name + (args.length == 0 ? "" : " " + Joiner.on(' ').join(args));
    }
}
