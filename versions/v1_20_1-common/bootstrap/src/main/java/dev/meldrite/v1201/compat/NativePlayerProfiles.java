package dev.meldrite.v1201.compat;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;

/** The explicit Bukkit profile API does not alter entity UUIDs or replace native players. */
public final class NativePlayerProfiles {
    private NativePlayerProfiles() {}
    public static GameProfile copy(GameProfile current, com.destroystokyo.paper.profile.PlayerProfile value) {
        if (value == null) throw new IllegalArgumentException("Player profile is required");
        var source = com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(value);
        var result = new GameProfile(current.getId(), source.getName() == null ? current.getName() : source.getName());
        result.getProperties().putAll(source.getProperties());
        return result;
    }
    public static void replace(CraftPlayer facade, com.destroystokyo.paper.profile.PlayerProfile value) {
        var player = facade.getHandle();
        var profile = copy(player.getGameProfile(), value);
        if (player.connection == null) {
            ((PaperPlayerProfileAccess) player).meldrite$setGameProfile(profile);
            return;
        }
        var viewers = facade.getServer().getOnlinePlayers().stream()
                .filter(viewer -> viewer.canSee(facade)).filter(CraftPlayer.class::isInstance)
                .map(CraftPlayer.class::cast).toList();
        for (var viewer : viewers) {
            if (viewer == facade) player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(java.util.List.of(player.getUUID())));
            else NativePlayerVisibility.update(viewer.getHandle(), player, false);
        }
        ((PaperPlayerProfileAccess) player).meldrite$setGameProfile(profile);
        for (var viewer : viewers) {
            if (viewer == facade) player.connection.send(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(java.util.List.of(player)));
            else NativePlayerVisibility.update(viewer.getHandle(), player, true);
        }
        refresh(player);
        facade.meldrite$restoreClientState();
    }
    private static void refresh(ServerPlayer player) {
        var world = player.serverLevel();
        var connection = player.connection;
        connection.send(new net.minecraft.network.protocol.game.ClientboundRespawnPacket(
                world.dimensionTypeId(), world.dimension(), net.minecraft.world.level.biome.BiomeManager.obfuscateSeed(world.getSeed()),
                player.gameMode.getGameModeForPlayer(), player.gameMode.getPreviousGameModeForPlayer(),
                world.isDebug(), world.isFlat(), (byte) 3, player.getLastDeathLocation(), player.getPortalCooldown()));
        player.onUpdateAbilities();
        connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(), java.util.Set.of());
        var manager = player.server.getPlayerList();
        manager.sendPlayerPermissionLevel(player);
        manager.sendLevelInfo(player, world);
        manager.sendAllPlayerInfo(player);
        connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(player.getInventory().selected));
        connection.send(new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(player.experienceProgress, player.totalExperience, player.experienceLevel));
        for (var effect : player.getActiveEffects()) connection.send(new net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket(player.getId(), effect));
    }
}
