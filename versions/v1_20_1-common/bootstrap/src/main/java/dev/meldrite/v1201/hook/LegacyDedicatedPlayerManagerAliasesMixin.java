package dev.meldrite.v1201.hook;

import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Location;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.spongepowered.asm.mixin.Mixin;

/** Bukkit respawn bridge to the native 1.20.1 player manager. */
@Mixin(DedicatedPlayerList.class)
public abstract class LegacyDedicatedPlayerManagerAliasesMixin {
    public ServerPlayer respawn(ServerPlayer player, ServerLevel world, boolean alive,
            Location location, boolean flag, PlayerRespawnEvent.RespawnReason reason) {
        return dev.meldrite.v1201.compat.NativePlayerRespawn.requested(location, reason,
                () -> ((DedicatedPlayerList) (Object) this).respawn(player, alive));
    }
}
