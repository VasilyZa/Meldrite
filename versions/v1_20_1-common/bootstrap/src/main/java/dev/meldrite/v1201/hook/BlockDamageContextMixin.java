package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({net.minecraft.world.level.block.CactusBlock.class, net.minecraft.world.level.block.SweetBerryBushBlock.class, net.minecraft.world.level.block.CampfireBlock.class, net.minecraft.world.level.block.BaseFireBlock.class})
public abstract class BlockDamageContextMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean meldrite$blockDamage(Entity entity, DamageSource source, float amount, Operation<Boolean> original, @Local(argsOnly = true) BlockPos position) { return NativeDamageEvents.withBlock(entity, position, () -> original.call(entity, source, amount)); }
}
