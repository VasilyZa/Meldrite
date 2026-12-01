package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathRespawnMixin {
    @WrapOperation(method = "restoreFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"), require = 1)
    private boolean meldrite$copyKeptInventory(GameRules rules, GameRules.Key<GameRules.BooleanValue> key,
                                              Operation<Boolean> original, ServerPlayer previous, boolean alive) {
        return NativePlayerDeathEvents.copyInventory(previous, alive, original.call(rules, key));
    }

    @WrapOperation(method = "restoreFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;setScore(I)V"), require = 2)
    private void meldrite$preserveNativeScorePolicy(ServerPlayer replacement, int score, Operation<Void> original,
                                                   ServerPlayer previous, boolean alive) {
        original.call(replacement, NativePlayerDeathEvents.copiedScore(previous, alive, score, replacement.getScore()));
    }

    @Inject(method = "restoreFrom", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerPlayer;enchantmentSeed:I", opcode = Opcodes.PUTFIELD), require = 1)
    private void meldrite$restoreDeathExperience(ServerPlayer previous, boolean alive, CallbackInfo callback) {
        NativePlayerDeathEvents.restore((ServerPlayer) (Object) this, previous, alive);
    }
}
