package dev.meldrite.v1201.hook;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CompoundContainer.class)
public interface DoubleInventoryAccessMixin {
    @Accessor("container1") Container meldrite$first();
    @Accessor("container2") Container meldrite$second();
}
