package dev.meldrite.v1201.compat;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;

public final class NativeProjectilePlatform {
    private NativeProjectilePlatform() { }

    public static void collide(Projectile projectile, HitResult hit, Runnable original) {
        NativeProjectileEvents.collide(projectile, hit, original);
    }
}
