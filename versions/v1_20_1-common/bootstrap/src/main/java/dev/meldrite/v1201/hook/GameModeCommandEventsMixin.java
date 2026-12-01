package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.context.CommandContext;
import dev.meldrite.v1201.compat.NativeGameModeChanges;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.DefaultGameModeCommands;
import net.minecraft.server.commands.GameModeCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.bukkit.event.player.PlayerGameModeChangeEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameModeCommand.class)
public abstract class GameModeCommandEventsMixin {
    @WrapOperation(method = "setMode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;setGameMode(Lnet/minecraft/world/level/GameType;)Z"), require = 1)
    private static boolean meldrite$commandCause(ServerPlayer player, GameType mode, Operation<Boolean> original,
            CommandContext<CommandSourceStack> context) {
        return NativeGameModeChanges.withCause(player, Cause.COMMAND, context.getSource(), () -> original.call(player, mode));
    }

    @Mixin(DefaultGameModeCommands.class)
    public abstract static class DefaultMode {
        @WrapOperation(method = "setMode", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/server/level/ServerPlayer;setGameMode(Lnet/minecraft/world/level/GameType;)Z"), require = 1)
        private static boolean meldrite$defaultModeCause(ServerPlayer player, GameType mode, Operation<Boolean> original,
                CommandSourceStack source) {
            return NativeGameModeChanges.withCause(player, Cause.DEFAULT_GAMEMODE, source, () -> original.call(player, mode));
        }
    }
}
