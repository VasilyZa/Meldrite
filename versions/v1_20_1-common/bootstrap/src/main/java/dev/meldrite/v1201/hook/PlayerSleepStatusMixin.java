package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.PaperPlayerAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ignored sleepers count toward the threshold, but a real sleeper must start the night skip. */
@Mixin(SleepStatus.class)
public abstract class PlayerSleepStatusMixin {
    @Unique private boolean meldrite$hasIgnoredPlayers;
    @Unique private boolean meldrite$hasActualSleeper;
    @Shadow public abstract int sleepersNeeded(int percentage);
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSleeping()Z"))
    private boolean meldrite$countIgnored(ServerPlayer player) {
        return player.isSleeping() || ((PaperPlayerAccess) player).meldrite$playerState().sleepingIgnored;
    }
    @Inject(method = "update", at = @At("RETURN"))
    private void meldrite$actualSleeper(java.util.List<ServerPlayer> players, CallbackInfoReturnable<Boolean> ci) {
        meldrite$hasIgnoredPlayers = false;
        meldrite$hasActualSleeper = false;
        for (var player : players) if (!player.isSpectator()) {
            meldrite$hasIgnoredPlayers |= ((PaperPlayerAccess) player).meldrite$playerState().sleepingIgnored;
            meldrite$hasActualSleeper |= player.isSleeping();
        }
    }
    @Inject(method = "areEnoughSleeping", at = @At("RETURN"), cancellable = true)
    private void meldrite$requireActualSleeper(int percentage, CallbackInfoReturnable<Boolean> ci) {
        if (meldrite$hasIgnoredPlayers && !meldrite$hasActualSleeper && ci.getReturnValue()) ci.setReturnValue(false);
    }
    @Inject(method = "areEnoughDeepSleeping", at = @At("RETURN"), cancellable = true)
    private void meldrite$deepSleep(int percentage, java.util.List<ServerPlayer> players, CallbackInfoReturnable<Boolean> ci) {
        int count = 0; boolean anyDeepSleep = false; boolean anyIgnored = false;
        for (var player : players) {
            boolean deep = player.isSleepingLongEnough(); anyDeepSleep |= deep;
            boolean ignored = !player.isSpectator() && ((PaperPlayerAccess) player).meldrite$playerState().sleepingIgnored;
            anyIgnored |= ignored;
            if (deep || ignored) count++;
        }
        if (anyIgnored && !ci.getReturnValue() && anyDeepSleep && count >= sleepersNeeded(percentage)) ci.setReturnValue(true);
    }
}
