package dev.meldrite.v1201.hook;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Mixin;

/** Official 1.20.1 NBT list entry points under legacy method names. */
@Mixin(ListTag.class)
public abstract class LegacyNbtListAliasesMixin {
    public Tag k(int index) {
        return ((ListTag) (Object) this).get(index);
    }

    public boolean b(int index, Tag value) {
        return ((ListTag) (Object) this).addTag(index, value);
    }

    /** Matches the modern Mojang helper: invalid or non-compound entries yield a fresh empty compound. */
    public net.minecraft.nbt.CompoundTag getCompoundOrEmpty(int index) {
        return ((ListTag) (Object) this).getCompound(index);
    }
}
