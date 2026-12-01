package org.bukkit.craftbukkit.command;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.command.defaults.PluginsCommand;

/** Exposes the same known-command map that CraftBukkit plugins inspect. */
public class CraftCommandMap extends SimpleCommandMap {
    private final Map<String, VanillaCommandWrapper> nativeCommands = new LinkedHashMap<>();
    private final Map<String, NativeFallback> nativeFallbacks = new LinkedHashMap<>();
    private Commands nativeDispatcher;

    private record NativeFallback(LiteralCommandNode<CommandSourceStack> node,
                                  com.mojang.brigadier.Command<CommandSourceStack> executor,
                                  List<CommandNode<CommandSourceStack>> children) {
        boolean unchanged() {
            return node.getCommand() == executor && node.getChildren().size() == children.size()
                    && children.stream().allMatch(child -> node.getChild(child.getName()) == child);
        }
    }

    public CraftCommandMap(Server server) {
        super(server);
        register("bukkit", new PluginsCommand("plugins"));
    }
    @Override public synchronized boolean register(String label, String fallbackPrefix, Command command) {
        // The superclass registers default commands before this class's fields are initialized.
        if (nativeCommands == null || nativeCommands.isEmpty()) return super.register(label, fallbackPrefix, command);
        var labels = new ArrayList<>(command.getAliases());
        labels.add(label);
        Map<String, VanillaCommandWrapper> displaced = new LinkedHashMap<>();
        for (String name : labels) {
            String key = name.toLowerCase(Locale.ENGLISH).trim();
            VanillaCommandWrapper nativeCommand = nativeCommands.get(key);
            if (nativeCommand != null && knownCommands.remove(key, nativeCommand)) displaced.put(key, nativeCommand);
        }
        try {
            return super.register(label, fallbackPrefix, command);
        } finally {
            displaced.forEach(knownCommands::putIfAbsent);
            var unused = new LinkedHashSet<>(nativeCommands.values());
            nativeCommands.entrySet().removeIf(entry -> knownCommands.get(entry.getKey()) != entry.getValue());
            unused.removeAll(nativeCommands.values());
            unused.forEach(nativeCommand -> nativeCommand.unregister(this));
        }
    }

    @Override public synchronized void clearCommands() {
        super.clearCommands();
        nativeCommands.clear();
        register("bukkit", new PluginsCommand("plugins"));
    }
    public Map<String, Command> getKnownCommands() { return knownCommands; }

    /** Bukkit commands to publish into Brigadier, excluding routes that already originate there. */
    public synchronized Map<String, Command> getBukkitCommands() {
        Map<String, Command> commands = new LinkedHashMap<>(knownCommands);
        nativeCommands.forEach((label, command) -> commands.remove(label, command));
        return commands;
    }

    /** Mirrors native roots and their minecraft fallback routes into the Bukkit command map. */
    public synchronized void synchronizeNativeCommands(Commands dispatcher, Predicate<CommandNode<CommandSourceStack>> isBukkitOrigin) {
        var root = dispatcher.getDispatcher().getRoot();
        if (nativeDispatcher == dispatcher) {
            nativeFallbacks.forEach((label, fallback) -> {
                if (root.getChild(label) == fallback.node() && fallback.unchanged()) BukkitCommandTree.remove(root, label);
            });
        }
        nativeFallbacks.clear();
        Map<String, CommandNode<CommandSourceStack>> routes = new LinkedHashMap<>();
        for (CommandNode<CommandSourceStack> node : root.getChildren()) {
            if (node instanceof LiteralCommandNode<?> && !isBukkitOrigin.test(node)) {
                routes.put(node.getName().toLowerCase(Locale.ENGLISH), node);
            }
        }
        // Explicit native namespaces take precedence over generated fallback labels.
        for (var entry : new ArrayList<>(routes.entrySet())) {
            if (entry.getKey().contains(":")) continue;
            String label = "minecraft:" + entry.getKey();
            if (root.getChild(label) != null) continue;
            var source = entry.getValue();
            var alias = new LiteralCommandNode<>(label, source.getCommand(), source.getRequirement(),
                    source.getRedirect(), source.getRedirectModifier(), source.isFork());
            source.getChildren().forEach(alias::addChild);
            root.addChild(alias);
            nativeFallbacks.put(label, new NativeFallback(alias, alias.getCommand(), List.copyOf(alias.getChildren())));
            routes.put(label, source);
        }
        var unused = new LinkedHashSet<>(nativeCommands.values());
        nativeCommands.entrySet().removeIf(entry -> {
            VanillaCommandWrapper command = entry.getValue();
            if (nativeDispatcher == dispatcher && routes.get(entry.getKey()) == command.vanillaCommand
                    && knownCommands.get(entry.getKey()) == command) return false;
            knownCommands.remove(entry.getKey(), command);
            return true;
        });
        unused.removeAll(nativeCommands.values());
        unused.forEach(command -> command.unregister(this));
        nativeDispatcher = dispatcher;
        Map<CommandNode<CommandSourceStack>, VanillaCommandWrapper> wrappers = new IdentityHashMap<>();
        nativeCommands.values().forEach(command -> wrappers.put(command.vanillaCommand, command));
        for (var entry : routes.entrySet()) {
            String label = entry.getKey();
            if (knownCommands.containsKey(label)) continue;
            var command = wrappers.get(entry.getValue());
            if (command == null) {
                command = new VanillaCommandWrapper(dispatcher, entry.getValue());
                if (!command.register(this)) throw new IllegalStateException("NATIVE_COMMAND_REGISTER_REJECTED: " + label);
                wrappers.put(entry.getValue(), command);
            }
            knownCommands.put(label, command);
            nativeCommands.put(label, command);
        }
    }
}
