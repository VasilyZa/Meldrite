package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeProjectileEvents;
import dev.meldrite.v1201.compat.NativeProjectileImpactAccess;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ForgeEventFactory.class, remap = false)
public abstract class ProjectileImpactEventsMixin {
    @WrapMethod(method = "onProjectileImpact", remap = false)
    private static boolean meldrite$impact(Projectile projectile, HitResult hit, Operation<Boolean> original) {
        boolean cancelled = original.call(projectile, hit);
        if (cancelled) {
            ((NativeProjectileImpactAccess) projectile).meldrite$pendingImpact(null);
            return true;
        }
        return !NativeProjectileEvents.prepare(projectile, hit);
    }

    @WrapMethod(method = "onProjectileImpactResultNullable", remap = false)
    private static ImpactResult meldrite$nullableImpact(Projectile projectile, HitResult hit,
                                                       Operation<ImpactResult> original) {
        ImpactResult result = original.call(projectile, hit);
        if (!meldrite$processes(result, hit)) {
            ((NativeProjectileImpactAccess) projectile).meldrite$pendingImpact(null);
            return result;
        }
        // Forge uses null here to retain cancellation semantics for both entity and block hits.
        return NativeProjectileEvents.prepare(projectile, hit) ? result : null;
    }

    private static boolean meldrite$processes(ImpactResult result, HitResult hit) {
        return result == ImpactResult.DEFAULT || result == ImpactResult.STOP_AT_CURRENT
                || result == ImpactResult.SKIP_ENTITY && hit.getType() == HitResult.Type.BLOCK;
    }
}
