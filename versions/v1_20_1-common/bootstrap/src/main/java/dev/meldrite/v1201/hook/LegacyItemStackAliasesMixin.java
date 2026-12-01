package dev.meldrite.v1201.hook;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Keeps the official 1.20.1 ItemStack NBT entry points available to
 * libraries that were compiled against the obfuscated server jar.
 */
@Mixin(ItemStack.class)
public abstract class LegacyItemStackAliasesMixin {
    /** Official getNbt() */
    public CompoundTag v() {
        return ((ItemStack) (Object) this).getTag();
    }

    public CompoundTag s() { return ((ItemStack) (Object) this).getTag(); }
    public CompoundTag t() { return ((ItemStack) (Object) this).getTag(); }

    /** Official hasNbt() */
    public boolean u() {
        return ((ItemStack) (Object) this).hasTag();
    }

    /** Official getOrCreateNbt() */
    public CompoundTag w() {
        return ((ItemStack) (Object) this).getOrCreateTag();
    }

    public void c(CompoundTag nbt) {
        ((ItemStack) (Object) this).setTag(nbt);
    }

    public CompoundTag b(CompoundTag nbt) {
        return ((ItemStack) (Object) this).save(nbt);
    }
}
