package dev.meldrite.v1201.hook;

import com.google.common.collect.ImmutableList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface EntitySerializationAccessor {
    @Accessor("passengers") ImmutableList<Entity> meldrite$getPassengerList();
    @Accessor("passengers") void meldrite$setPassengerList(ImmutableList<Entity> passengers);
}
