package dev.meldrite.v1201.hook;

import java.util.Map;
import java.util.UUID;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerList.class)
public interface PlayerManagerStatisticsAccess {
    @Accessor("stats") Map<UUID, ServerStatsCounter> meldrite$statistics();
}
