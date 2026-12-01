package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.ConduitBlockEntity;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ConduitBlockEntity.class)
public abstract class ConduitPotionEffectsMixin {
    @WrapOperation(method = "applyEffects", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"),
            require = 1, allow = 1)
    private static boolean meldrite$conduit(Player player, MobEffectInstance effect, Operation<Boolean> original) {
        return NativeEffectEvents.withCause(player, Cause.CONDUIT, () -> original.call(player, effect));
    }
}
