package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.util.TriState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.permission.PermissionAPI;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import net.minecraftforge.server.permission.nodes.PermissionTypes;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftHumanEntity;

/** Bridges registered boolean nodes and supplies Bukkit decisions at Forge's default resolver boundary. */
public final class ForgePermissionBridge {
    private static final ThreadLocal<Set<Query>> ACTIVE_QUERIES = new ThreadLocal<>();

    private record Query(UUID player, String node) { }

    private ForgePermissionBridge() { }

    public static void install() {
        NativePermissions.bind(ForgePermissionBridge::query, ForgePermissionBridge::knownNodes);
    }

    private static String normalize(String node) {
        return node.toLowerCase(Locale.ENGLISH);
    }

    private static Set<String> knownNodes() {
        var nodes = new HashSet<String>();
        for (var node : PermissionAPI.getRegisteredNodes()) {
            if (PermissionTypes.BOOLEAN.equals(node.getType())) nodes.add(normalize(node.getNodeName()));
        }
        return nodes;
    }

    private static TriState query(CommandSourceStack source, String name) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return TriState.NOT_SET;
        var key = new Query(player.getUUID(), normalize(name));
        var active = ACTIVE_QUERIES.get();
        if (active != null && active.contains(key)) return TriState.NOT_SET;

        PermissionNode<?> matched = null;
        for (var node : PermissionAPI.getRegisteredNodes()) {
            if (!PermissionTypes.BOOLEAN.equals(node.getType()) || !normalize(node.getNodeName()).equals(key.node())) continue;
            // Bukkit names are case-insensitive, so a case-only collision has no unique Forge counterpart.
            if (matched != null) return TriState.NOT_SET;
            matched = node;
        }
        if (matched == null) return TriState.NOT_SET;
        PermissionNode<?> node = matched;
        return withQuery(player.getUUID(), node,
                () -> TriState.byBoolean((Boolean) PermissionAPI.getPermission(player, node)));
    }

    /** Tracks the original typed Forge call while its selected handler executes. */
    public static <T> T withQuery(UUID player, PermissionNode<?> node, Supplier<T> invocation) {
        if (!PermissionTypes.BOOLEAN.equals(node.getType())) return invocation.get();
        var active = ACTIVE_QUERIES.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE_QUERIES.set(active);
        }
        var key = new Query(player, normalize(node.getNodeName()));
        boolean added = active.add(key);
        try { return invocation.get(); }
        finally {
            if (added) active.remove(key);
            if (active.isEmpty()) ACTIVE_QUERIES.remove();
        }
    }

    /** Handlers retain their own decisions and reach Bukkit only when using a boolean node's default resolver. */
    public static <T> PermissionNode.PermissionResolver<T> defaultResolver(
            PermissionNode<T> node, PermissionNode.PermissionResolver<T> original) {
        if (!PermissionTypes.BOOLEAN.equals(node.getType())) return original;
        return (player, uuid, context) -> {
            var decision = NativePermissions.withoutProvider(() -> bukkitValue(player, node.getNodeName()));
            if (decision == TriState.NOT_SET) return original.resolve(player, uuid, context);
            return node.getType().typeToken().cast(decision == TriState.TRUE);
        };
    }

    private static TriState bukkitValue(ServerPlayer player, String name) {
        if (player == null || Bukkit.getServer() == null) return TriState.NOT_SET;
        var facade = Bukkit.getPlayer(player.getUUID());
        return facade instanceof CraftHumanEntity human && human.getHandle() == player
                ? human.meldrite$bukkitPermissionValue(normalize(name)) : TriState.NOT_SET;
    }
}
