package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ExplosiveProjectileNativeAccess;
import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.event.block.BlockIgniteEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SmallFireball.class)
public abstract class SmallFireballIgnitionEventsMixin {
    @WrapOperation(method = "onHitBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 1)
    private boolean meldrite$ignite(Level world, BlockPos pos, BlockState fire, Operation<Boolean> original) {
        var projectile = (SmallFireball) (Object) this;
        return ((ExplosiveProjectileNativeAccess) projectile).meldrite$resolveIncendiary(true)
                && NativeIgnitionEvents.allow(world, pos, BlockIgniteEvent.IgniteCause.FIREBALL, projectile, null)
                && original.call(world, pos, fire);
    }
}
