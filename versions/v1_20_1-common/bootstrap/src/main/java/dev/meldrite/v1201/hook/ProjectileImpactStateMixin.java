package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeProjectileEvents;
import dev.meldrite.v1201.compat.NativeProjectileImpactAccess;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Projectile.class)
public abstract class ProjectileImpactStateMixin implements NativeProjectileImpactAccess {
    @Unique private NativeProjectileEvents.Impact meldrite$pendingImpact;

    @Override public NativeProjectileEvents.Impact meldrite$pendingImpact() { return meldrite$pendingImpact; }
    @Override public void meldrite$pendingImpact(NativeProjectileEvents.Impact impact) { meldrite$pendingImpact = impact; }

    @WrapMethod(method = "onHit")
    private void meldrite$finishImpact(HitResult hit, Operation<Void> original) {
        try {
            original.call(hit);
        } finally {
            NativeProjectileEvents.finish((Projectile) (Object) this, hit);
        }
    }

    @WrapOperation(method = "onHitBlock", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;onProjectileHit(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/entity/projectile/Projectile;)V"),
            require = 1, allow = 1)
    private void meldrite$blockCallback(BlockState receiver, Level world, BlockState state, BlockHitResult hit,
                                        Projectile projectile, Operation<Void> original) {
        if (NativeProjectileEvents.allowBlockCallback(projectile, hit)) {
            original.call(receiver, world, state, hit, projectile);
        }
    }
}
