package dev.meldrite.v1201.compat;

import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.ForgeEventFactory;

/** Programmatic hits retain Forge's impact event, including the firework override. */
public final class NativeProjectilePlatform {
    private NativeProjectilePlatform() { }

    public static void collide(Projectile projectile, HitResult hit, Runnable original) {
        try {
            if (projectile instanceof FireworkRocketEntity) {
                original.run();
            } else if (!ForgeEventFactory.onProjectileImpact(projectile, hit)) {
                NativeProjectileEvents.collide(projectile, hit, original);
            }
        } finally {
            NativeProjectileEvents.finish(projectile, hit);
        }
    }
}
