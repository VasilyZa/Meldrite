package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.UUID;
import net.minecraft.world.entity.item.ItemEntity;

/** Native ItemEntity fields used by the Paper CraftItem projection. */
@Mixin(ItemEntity.class)
public interface ItemEntityStateAccessor {
    @Accessor("age") int meldrite$getItemAge();
    @Accessor("age") void meldrite$setItemAge(int value);
    @Accessor("pickupDelay") int meldrite$getPickupDelay();
    @Accessor("pickupDelay") void meldrite$setPickupDelay(int value);
    @Accessor("health") int meldrite$getHealth();
    @Accessor("health") void meldrite$setHealth(int value);
    @Accessor("target") UUID meldrite$getOwner();
    @Accessor("target") void meldrite$setOwner(UUID value);
    @Accessor("thrower") UUID meldrite$getThrower();
    @Accessor("thrower") void meldrite$setThrower(UUID value);
    @Invoker("isMergable") boolean meldrite$isMergable();
}
