package dev.meldrite.v1201.hook;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native collections shared by asynchronous API reads and status queries. */
@Mixin(PlayerList.class)
public abstract class PlayerManagerStatisticsConcurrencyMixin {
    @Shadow @Final @Mutable private Map<UUID, ServerStatsCounter> stats;
    @Shadow @Final @Mutable private java.util.List<net.minecraft.server.level.ServerPlayer> players;
    @Inject(method = "<init>", at = @At("RETURN"))
    private void meldrite$publishStatisticsConcurrently(CallbackInfo callback) {
        stats = new ConcurrentHashMap<>(stats);
    }
    @Redirect(method = "<init>", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/server/players/PlayerList;players:Ljava/util/List;"))
    private void meldrite$initializeConcurrentPlayers(PlayerList manager,
            java.util.List<net.minecraft.server.level.ServerPlayer> initialPlayers) {
        // Forge captures players in its read-only view during construction.
        // Install the concurrent roster before that view is created.
        players = new java.util.concurrent.CopyOnWriteArrayList<>(initialPlayers);
    }
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "getPlayerStats")
    private ServerStatsCounter meldrite$serializeStatisticsCreation(net.minecraft.world.entity.player.Player player,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<ServerStatsCounter> original) {
        // Preserve vanilla legacy-file migration, but share its publication lock with offline reads.
        synchronized (stats) { return original.call(player); }
    }
}
