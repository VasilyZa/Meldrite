package dev.meldrite.v1201.hook;

import java.util.UUID;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemEntity.class)
public interface ItemEntityPaperAccessMixin {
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
}
