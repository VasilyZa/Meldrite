package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeStatisticEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(StatsCounter.class)
public abstract class StatisticIncrementEventsMixin {
    @WrapMethod(method = "increment", require = 1)
    private void meldrite$increment(Player player, Stat<?> statistic, int amount, Operation<Void> original) {
        if (NativeStatisticEvents.allowIncrement((StatsCounter) (Object) this, player, statistic, amount)) {
            original.call(player, statistic, amount);
        }
    }

    @Mixin(ServerPlayer.class)
    public abstract static class Award {
        @WrapMethod(method = "awardStat(Lnet/minecraft/stats/Stat;I)V", require = 1)
        private void meldrite$award(Stat<?> statistic, int amount, Operation<Void> original) {
            try (var award = NativeStatisticEvents.beginAward((ServerPlayer) (Object) this, statistic, amount)) {
                if (award == null || award.accepted()) original.call(statistic, amount);
            }
        }
    }
}
