package dev.meldrite.v1201.hook;

import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Projectile.class)
public interface ProjectileEntityAccess {
    @Accessor("cachedOwner") Entity meldrite$getOwner();
    @Accessor("cachedOwner") void meldrite$setOwner(Entity owner);
    @Accessor("ownerUUID") UUID meldrite$getOwnerUuid();
    @Accessor("ownerUUID") void meldrite$setOwnerUuid(UUID ownerUuid);
    @Accessor("leftOwner") boolean meldrite$hasLeftOwner();
    @Accessor("leftOwner") void meldrite$setLeftOwner(boolean value);
    @Accessor("hasBeenShot") boolean meldrite$hasBeenShot();
    @Accessor("hasBeenShot") void meldrite$setBeenShot(boolean value);
    @Invoker("canHitEntity") boolean meldrite$canHit(Entity entity);
    @Invoker("onHitEntity") void meldrite$onEntityHit(EntityHitResult result);
    @Invoker("onHit") void meldrite$onCollision(HitResult result);
}
