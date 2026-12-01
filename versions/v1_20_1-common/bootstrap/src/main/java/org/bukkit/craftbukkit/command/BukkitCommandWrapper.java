package org.bukkit.craftbukkit.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import org.bukkit.command.Command;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;

/** Exposes a Bukkit command as a Brigadier literal and greedy argument. */
public class BukkitCommandWrapper implements com.mojang.brigadier.Command<CommandSourceStack>,
        Predicate<CommandSourceStack>, com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> {
    private final CraftServer server;
    private final Command command;

    public BukkitCommandWrapper(CraftServer server, Command command) {
        this.server = java.util.Objects.requireNonNull(server, "server");
        this.command = java.util.Objects.requireNonNull(command, "command");
    }

    boolean wraps(Command candidate) { return command == candidate; }

    public boolean sameCommand(BukkitCommandWrapper other) { return command == other.command; }

    public org.bukkit.plugin.Plugin owner() {
        return command instanceof org.bukkit.command.PluginIdentifiableCommand owned ? owned.getPlugin() : null;
    }

    public LiteralCommandNode<CommandSourceStack> register(CommandDispatcher<CommandSourceStack> dispatcher, String label) {
        LiteralArgumentBuilder<CommandSourceStack> literal = LiteralArgumentBuilder.<CommandSourceStack>literal(label)
                .requires(this).executes(this);
        literal.then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("args", StringArgumentType.greedyString())
                .suggests(this).executes(this));
        LiteralCommandNode<CommandSourceStack> node = literal.build();
        dispatcher.getRoot().addChild(node);
        return node;
    }

    @Override public boolean test(CommandSourceStack source) { return command.testPermissionSilent(toBukkit(source)); }

    @Override public int run(CommandContext<CommandSourceStack> context) {
        CommandSender sender = toBukkit(context.getSource());
        try {
            return server.dispatchCommand(sender, context.getInput().substring(context.getRange().getStart())) ? 1 : 0;
        } catch (CommandException failure) {
            sender.sendMessage(org.bukkit.ChatColor.RED + "An internal error occurred while attempting to perform this command");
            server.getLogger().log(java.util.logging.Level.SEVERE, "Error executing Bukkit command", failure);
            return 0;
        }
    }

    @Override public CompletableFuture<Suggestions> getSuggestions(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        String input = builder.getInput();
        var source = context.getSource();
        var position = source.getPosition();
        var world = source.getLevel();
        var location = world == null ? null : new org.bukkit.Location(server.getWorld(org.bukkit.NamespacedKey.fromString(world.dimension().location().toString())),
                position.x, position.y, position.z);
        List<String> values = server.getCommandMap().tabComplete(toBukkit(source), input.substring(context.getRange().getStart()), location);
        SuggestionsBuilder target = builder.createOffset(input.lastIndexOf(' ') + 1);
        if (values != null) for (String value : values) target.suggest(value);
        return target.buildFuture();
    }

    private CommandSender toBukkit(CommandSourceStack source) {
        return ((com.destroystokyo.paper.brigadier.BukkitBrigadierCommandSource) (Object) source).getBukkitSender();
    }
}
