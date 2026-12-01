package dev.meldrite.v1201.bridge;

import java.util.List;
import net.minecraft.world.entity.player.Player;

/** Runtime bridge for the viewer list exposed by Bukkit's player inventory. */
public interface PlayerInventoryViewersAccess {
    List<Player> meldrite$getViewers();
}
