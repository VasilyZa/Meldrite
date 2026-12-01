package dev.meldrite.v1201.hook;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.item.alchemy.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(AreaEffectCloud.class)
public interface AreaEffectCloudEntityPaperAccessMixin {
    @Accessor("waitTime") int meldrite$getWaitTime();
    @Accessor("waitTime") void meldrite$setWaitTime(int value);
    @Accessor("reapplicationDelay") int meldrite$getReapplicationDelay();
    @Accessor("reapplicationDelay") void meldrite$setReapplicationDelay(int value);
    @Accessor("durationOnUse") int meldrite$getDurationOnUse();
    @Accessor("durationOnUse") void meldrite$setDurationOnUse(int value);
    @Accessor("radiusOnUse") float meldrite$getRadiusOnUse();
    @Accessor("radiusOnUse") void meldrite$setRadiusOnUse(float value);
    @Accessor("radiusPerTick") float meldrite$getRadiusGrowth();
    @Accessor("radiusPerTick") void meldrite$setRadiusGrowth(float value);
    @Accessor("effects") List<MobEffectInstance> meldrite$effects();
    @Accessor("potion") Potion meldrite$getPotion();
    @Accessor("ownerUUID") java.util.UUID meldrite$getOwnerUuid();
    @Accessor("ownerUUID") void meldrite$setOwnerUuid(java.util.UUID value);
    @Invoker("updateColor") void meldrite$updateColor();
}
