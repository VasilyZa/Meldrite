package dev.meldrite.v1201.hook;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FireworkRocketEntity.class)
public interface FireworkRocketEntityAccess {
    @Accessor("DATA_ID_FIREWORKS_ITEM") static EntityDataAccessor<ItemStack> meldrite$itemKey() { throw new AssertionError("Firework accessor mixin was not applied"); }
    @Accessor("DATA_SHOT_AT_ANGLE") static EntityDataAccessor<Boolean> meldrite$shotAtAngleKey() { throw new AssertionError("Firework accessor mixin was not applied"); }
    @Accessor("life") int meldrite$getLife();
    @Accessor("life") void meldrite$setLife(int value);
    @Accessor("lifetime") int meldrite$getLifeTime();
    @Accessor("lifetime") void meldrite$setLifeTime(int value);
    @Accessor("attachedToEntity") LivingEntity meldrite$getShooter();
    @Accessor("attachedToEntity") void meldrite$setShooter(LivingEntity value);
}
