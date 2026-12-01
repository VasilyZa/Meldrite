package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDeathEvents;
import dev.meldrite.v1201.hook.LivingEntityPaperAccessMixin;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathExperienceEventsMixin {
    @WrapOperation(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/common/ForgeHooks;onLivingDeath(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;)Z",
            remap = false), require = 1)
    private boolean meldrite$playerExperienceFallback(LivingEntity player, DamageSource source,
                                                      Operation<Boolean> original) {
        boolean cancelled = original.call(player, source);
        if (!cancelled) {
            // Spectators skip dropAllDeathLoot. Plugin-introduced XP still uses Forge's hook.
            NativeDeathEvents.experienceFallback(player, amount -> ForgeEventFactory.getExperienceDrop(player,
                    ((LivingEntityPaperAccessMixin) player).meldrite$getAttackingPlayer(), amount), true);
        }
        return cancelled;
    }
}
