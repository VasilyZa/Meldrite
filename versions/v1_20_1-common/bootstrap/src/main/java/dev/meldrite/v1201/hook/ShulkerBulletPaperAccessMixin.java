package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.ShulkerBulletNativeAccess;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShulkerBullet.class)
public interface ShulkerBulletPaperAccessMixin extends ShulkerBulletNativeAccess {
    @Override @Accessor("finalTarget") Entity meldrite$getTarget();
    @Override @Accessor("finalTarget") void meldrite$setTarget(Entity value);
    @Override @Accessor("currentMoveDirection") Direction meldrite$getDirection();
    @Override @Accessor("currentMoveDirection") void meldrite$setDirection(Direction value);
    @Override @Accessor("flightSteps") int meldrite$getFlightSteps();
    @Override @Accessor("flightSteps") void meldrite$setFlightSteps(int value);
    @Override @Accessor("targetDeltaX") double meldrite$getTargetX();
    @Override @Accessor("targetDeltaX") void meldrite$setTargetX(double value);
    @Override @Accessor("targetDeltaY") double meldrite$getTargetY();
    @Override @Accessor("targetDeltaY") void meldrite$setTargetY(double value);
    @Override @Accessor("targetDeltaZ") double meldrite$getTargetZ();
    @Override @Accessor("targetDeltaZ") void meldrite$setTargetZ(double value);
}
