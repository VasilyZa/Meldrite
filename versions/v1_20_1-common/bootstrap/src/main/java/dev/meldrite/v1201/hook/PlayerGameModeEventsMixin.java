package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeGameModeAccess;
import dev.meldrite.v1201.compat.NativeGameModeChanges;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerGameModeEventsMixin implements NativeGameModeAccess {
    @Shadow @Final protected ServerPlayer player;
    @Shadow public abstract GameType getGameModeForPlayer();
    @Unique private long meldrite$gameModeRevision;
    @Unique private boolean meldrite$dispatchingGameMode;

    @Inject(method = "setGameModeForPlayer", at = @At("HEAD"), require = 1)
    private void meldrite$modeCommitted(GameType requested, GameType previous, CallbackInfo callback) {
        ++meldrite$gameModeRevision;
    }

    @Override
    public long meldrite$gameModeRevision() { return meldrite$gameModeRevision; }

    @Override
    public boolean meldrite$allowGameMode(GameType requested) {
        if (!NativeEntityExtensions.eventsAvailable() || meldrite$dispatchingGameMode
                || PlayerGameModeChangeEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        long revision = meldrite$gameModeRevision;
        boolean allowed;
        meldrite$dispatchingGameMode = true;
        try {
            allowed = NativeGameModeChanges.dispatch(player, requested);
        } finally {
            meldrite$dispatchingGameMode = false;
        }
        return allowed && revision == meldrite$gameModeRevision && !player.isRemoved();
    }

    // Forge has already resolved and accepted PlayerChangeGameModeEvent at the ServerPlayer entry.
    @WrapMethod(method = "changeGameModeForPlayer", require = 1)
    private boolean meldrite$changeGameMode(GameType requested, Operation<Boolean> original) {
        return requested == getGameModeForPlayer() ? original.call(requested)
                : meldrite$allowGameMode(requested) && original.call(requested);
    }

    @Mixin(ServerPlayer.class)
    public abstract static class InitialMode {
        @Shadow private static GameType readPlayerMode(CompoundTag tag, String key) { throw new AssertionError(); }

        @WrapOperation(method = "loadGameTypes", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/server/level/ServerPlayerGameMode;setGameModeForPlayer(Lnet/minecraft/world/level/GameType;Lnet/minecraft/world/level/GameType;)V"), require = 1)
        private void meldrite$forcedLoginMode(ServerPlayerGameMode manager, GameType selected, GameType previous,
                Operation<Void> original, CompoundTag tag) {
            var player = (ServerPlayer) (Object) this;
            GameType saved = readPlayerMode(tag, "playerGameType");
            if (player.server.getForcedGameType() == null || selected == saved) {
                original.call(manager, selected, previous);
                return;
            }
            var access = (NativeGameModeAccess) manager;
            long revision = access.meldrite$gameModeRevision();
            boolean allowed = NativeGameModeChanges.withCause(player, PlayerGameModeChangeEvent.Cause.DEFAULT_GAMEMODE,
                    null, () -> access.meldrite$allowGameMode(selected));
            if (revision != access.meldrite$gameModeRevision()) return;
            GameType fallback = saved == null ? player.server.getDefaultGameType() : saved;
            original.call(manager, allowed ? selected : fallback, previous);
        }
    }
}
