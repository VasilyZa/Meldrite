package dev.meldrite.v1201.hook;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStack.class)
public interface ItemStackPaperAccessMixin {
    @Accessor("item") Item meldrite$getItem();
    @Mutable @Accessor("item") void meldrite$setItem(Item value);
    @Accessor("tag") void meldrite$setTag(CompoundTag value);
    @Accessor("count") void meldrite$setCount(int value);
}
