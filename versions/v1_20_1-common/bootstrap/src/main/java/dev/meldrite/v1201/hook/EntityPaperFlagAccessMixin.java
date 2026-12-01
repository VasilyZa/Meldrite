package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.Entity;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Entity.class)
public interface EntityPaperFlagAccessMixin {
    @Invoker("setSharedFlag") void meldrite$setFlag(int flag, boolean enabled);
    @Invoker("setRot") void meldrite$setRotation(float yaw, float pitch);
    @Invoker("isInRain") boolean meldrite$isBeingRainedOn();
    @Invoker("isInBubbleColumn") boolean meldrite$isInsideBubbleColumn();
    @Invoker("markHurt") void meldrite$scheduleVelocityUpdate();
    @Invoker("getSwimSound") SoundEvent meldrite$swimSound();
    @Invoker("getSwimSplashSound") SoundEvent meldrite$swimSplashSound();
    @Invoker("getSwimHighSpeedSplashSound") SoundEvent meldrite$swimHighSpeedSplashSound();
}
