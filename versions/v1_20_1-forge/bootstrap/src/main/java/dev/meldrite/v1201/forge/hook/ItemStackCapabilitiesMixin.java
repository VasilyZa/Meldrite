package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.compat.NativeItemExtensions;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraftforge.common.capabilities.CapabilityProvider;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Exposes Forge's actual provider state without constructing a second item stack. */
@Mixin(ItemStack.class)
public abstract class ItemStackCapabilitiesMixin extends CapabilityProvider<ItemStack> implements NativeItemExtensions.Access {
    @Shadow @Final @Mutable private Item item;
    @Shadow(remap = false) @Final @Mutable private Holder.Reference<Item> delegate;
    @Shadow(remap = false) private CompoundTag capNBT;
    @Shadow private CompoundTag tag;
    @Shadow private int count;
    @Unique private boolean meldrite$updatingItem;

    protected ItemStackCapabilitiesMixin() { super(ItemStack.class); }

    @Override
    public Item meldrite$currentItem() { return delegate == null ? item : delegate.value(); }

    @Override
    public CompoundTag meldrite$saveCapabilities() { return serializeCaps(); }

    @Override
    public void meldrite$loadCapabilities(CompoundTag capabilities) {
        meldrite$updateItem(meldrite$currentItem(), null, capabilities, false);
    }

    @Override
    public void meldrite$changeItem(Item replacement) {
        meldrite$updateItem(replacement, null, null, false);
    }

    @Override
    public void meldrite$applyItemMeta(Item replacement, CompoundTag updatedTag, CompoundTag capabilities) {
        meldrite$updateItem(replacement, updatedTag, capabilities, true);
    }

    @Unique
    private void meldrite$updateItem(Item replacement, CompoundTag updatedTag, CompoundTag capabilities, boolean updateTag) {
        if (meldrite$updatingItem) throw new IllegalStateException("FORGE_ITEM_CAPABILITY_REENTRANT_UPDATE");
        meldrite$updatingItem = true;
        try {
            meldrite$updateItemState(replacement, updatedTag, capabilities, updateTag);
        } finally {
            meldrite$updatingItem = false;
        }
    }

    @Unique
    private void meldrite$updateItemState(Item replacement, CompoundTag updatedTag, CompoundTag capabilities, boolean updateTag) {
        var stack = (ItemStack) (Object) this;
        if (stack == ItemStack.EMPTY) throw new IllegalArgumentException("Cannot update the shared empty item stack");
        Item currentItem = meldrite$currentItem();
        boolean changingItem = currentItem != java.util.Objects.requireNonNull(replacement, "item");
        if (!changingItem && !updateTag && capabilities == null) return;
        var replacementDelegate = ForgeRegistries.ITEMS.getDelegateOrThrow(replacement);
        var access = (CapabilityProviderAccessMixin) (Object) this;
        CapabilityDispatcher previousCapabilities = getCapabilities();
        CompoundTag saved = serializeCaps();
        CompoundTag previousCapabilitiesData = saved == null ? null : saved.copy();
        Item previousItem = item;
        var previousDelegate = delegate;
        CompoundTag previousData = capNBT;
        CompoundTag previousTag = tag == null ? null : tag.copy();
        int previousCount = count;
        boolean previousValidity = access.meldrite$capabilitiesValid();
        try {
            if (changingItem) {
                item = replacement;
                delegate = replacementDelegate;
                CompoundTag data = previousCapabilitiesData == null ? null : previousCapabilitiesData.copy();
                capNBT = data;
                // Keep the old provider alive until metadata and the new provider both accept the update.
                gatherCapabilities(() -> replacement.initCapabilities(stack, data));
                if (data != null) deserializeCaps(data);
            }
            if (updateTag) stack.setTag(updatedTag);
            if (capabilities != null) deserializeCaps(capabilities);
        } catch (RuntimeException | Error failure) {
            CapabilityDispatcher rejected = access.meldrite$getCapabilities();
            access.meldrite$setCapabilities(previousCapabilities);
            access.meldrite$setCapabilitiesValid(previousValidity);
            item = previousItem;
            delegate = previousDelegate;
            capNBT = previousData;
            tag = previousTag;
            count = previousCount;
            // Replacement initialization can query and mutate the previous provider before dispatch is rebound.
            try { deserializeCaps(previousCapabilitiesData == null ? new CompoundTag() : previousCapabilitiesData.copy()); }
            catch (RuntimeException | Error recoveryFailure) {
                failure.addSuppressed(new IllegalStateException("FORGE_ITEM_CAPABILITY_ROLLBACK_FAILED",
                        recoveryFailure == failure ? null : recoveryFailure));
            }
            try {
                if (rejected != null && rejected != previousCapabilities) rejected.invalidate();
            } catch (RuntimeException | Error cleanupFailure) {
                if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
            } finally {
                // Provider recovery and invalidation callbacks can also modify the owning stack.
                access.meldrite$setCapabilities(previousCapabilities);
                access.meldrite$setCapabilitiesValid(previousValidity);
                item = previousItem;
                delegate = previousDelegate;
                capNBT = previousData;
                tag = previousTag;
                count = previousCount;
            }
            throw failure;
        }
        if (changingItem && previousCapabilities != null) previousCapabilities.invalidate();
    }
}
