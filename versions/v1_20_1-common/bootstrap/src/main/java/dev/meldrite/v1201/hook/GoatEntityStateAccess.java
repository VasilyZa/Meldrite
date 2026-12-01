package dev.meldrite.v1201.hook;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.animal.goat.Goat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Goat.class)
public interface GoatEntityStateAccess {
    @Accessor("DATA_HAS_LEFT_HORN") static EntityDataAccessor<Boolean> meldrite$leftHorn() { throw new AssertionError("Mixin not applied"); }
    @Accessor("DATA_HAS_RIGHT_HORN") static EntityDataAccessor<Boolean> meldrite$rightHorn() { throw new AssertionError("Mixin not applied"); }
}
