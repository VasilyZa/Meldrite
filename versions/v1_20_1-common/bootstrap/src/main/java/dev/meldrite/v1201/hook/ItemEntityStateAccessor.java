package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Adds the native merge check to the item state used by event decisions. */
@Mixin(ItemEntity.class)
public interface ItemEntityStateAccessor extends ItemEntityPaperAccessMixin {
    @Invoker("isMergable") boolean meldrite$isMergable();
}
