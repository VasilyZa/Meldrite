package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeCampfireCookingAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CampfireBlockEntity.class)
public abstract class CampfireCookingMixin implements NativeCampfireCookingAccess {
    @Unique private final boolean[] meldrite$cookingDisabled = new boolean[4];

    @Override public boolean meldrite$isCookingDisabled(int slot) { return meldrite$cookingDisabled[slot]; }
    @Override public void meldrite$setCookingDisabled(int slot, boolean disabled) { meldrite$cookingDisabled[slot] = disabled; }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void meldrite$writeCookingState(CompoundTag nbt, CallbackInfo callback) {
        byte[] slots = new byte[meldrite$cookingDisabled.length];
        boolean disabled = false;
        for (int index = 0; index < slots.length; index++) {
            slots[index] = (byte) (meldrite$cookingDisabled[index] ? 1 : 0);
            disabled |= meldrite$cookingDisabled[index];
        }
        if (disabled) nbt.putByteArray("Paper.CookingDisabled", slots);
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void meldrite$readCookingState(CompoundTag nbt, CallbackInfo callback) {
        byte[] slots = nbt.getByteArray("Paper.CookingDisabled");
        for (int index = 0; index < meldrite$cookingDisabled.length; index++) {
            meldrite$cookingDisabled[index] = index < slots.length && slots[index] != 0;
        }
    }

    @Redirect(method = "cookTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/NonNullList;get(I)Ljava/lang/Object;", ordinal = 0))
    private static Object meldrite$skipDisabledSlot(NonNullList<ItemStack> items, int slot,
                                                   Level world, BlockPos position, BlockState state, CampfireBlockEntity campfire) {
        return ((NativeCampfireCookingAccess) campfire).meldrite$isCookingDisabled(slot) ? ItemStack.EMPTY : items.get(slot);
    }
}
