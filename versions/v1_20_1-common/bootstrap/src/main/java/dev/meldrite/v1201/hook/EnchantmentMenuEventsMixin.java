package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEnchantmentEvents;
import dev.meldrite.v1201.compat.NativeItemExtensions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuEventsMixin {
    @Shadow @Final private Container enchantSlots;
    @Shadow @Final public int[] costs;
    @Shadow @Final public int[] enchantClue;
    @Shadow @Final public int[] levelClue;
    @Unique private ServerPlayer meldrite$owner;
    @Unique private long meldrite$revision;
    @Unique private boolean meldrite$preparing;
    @Unique private boolean meldrite$enchantable;
    @Unique private int meldrite$power;
    @Unique private boolean meldrite$callback;
    @Unique private int meldrite$button = -1;
    @Unique private boolean meldrite$resolved;

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("RETURN"), require = 1, allow = 1)
    private void meldrite$owner(int id, Inventory inventory, ContainerLevelAccess access, CallbackInfo callback) {
        if (inventory.player instanceof ServerPlayer player) meldrite$owner = player;
    }

    @WrapMethod(method = "slotsChanged")
    private void meldrite$preparation(Container slots, Operation<Void> original) {
        ++meldrite$revision;
        boolean previousPreparing = meldrite$preparing;
        boolean previousEnchantable = meldrite$enchantable;
        int previousPower = meldrite$power;
        meldrite$preparing = slots == enchantSlots && !meldrite$callback
                && NativeEnchantmentEvents.prepareAvailable(meldrite$owner);
        meldrite$enchantable = true;
        meldrite$power = 0;
        try {
            original.call(slots);
        } finally {
            meldrite$preparing = previousPreparing;
            meldrite$enchantable = previousEnchantable;
            meldrite$power = previousPower;
        }
    }

    @WrapOperation(method = "slotsChanged", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;isEnchantable()Z"), require = 1, allow = 1)
    private boolean meldrite$enchantability(ItemStack item, Operation<Boolean> original) {
        boolean enchantable = original.call(item);
        if (!meldrite$preparing) return enchantable;
        meldrite$enchantable = enchantable;
        return true;
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getEnchantmentCost(Lnet/minecraft/util/RandomSource;IILnet/minecraft/world/item/ItemStack;)I"),
            require = 1, allow = 1)
    private int meldrite$power(RandomSource random, int slot, int power, ItemStack item, Operation<Integer> original) {
        if (meldrite$preparing) meldrite$power = power;
        return original.call(random, slot, power, item);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/inventory/EnchantmentMenu;broadcastChanges()V"), require = 1, allow = 1)
    private void meldrite$offers(EnchantmentMenu menu, Operation<Void> original,
                                @Local(argsOnly = true) Level world, @Local(argsOnly = true) BlockPos position) {
        if (meldrite$preparing && world instanceof ServerLevel serverWorld) {
            long revision = meldrite$revision;
            meldrite$callback = true;
            try {
                NativeEnchantmentEvents.prepare(menu, meldrite$owner, serverWorld, position, enchantSlots,
                        costs, enchantClue, levelClue, meldrite$power, meldrite$enchantable,
                        () -> meldrite$revision == revision);
            } finally {
                meldrite$callback = false;
            }
        }
        original.call(menu);
    }

    @WrapMethod(method = "clickMenuButton")
    private boolean meldrite$enchantment(Player player, int button, Operation<Boolean> original) {
        if (meldrite$callback) return false;
        int previousButton = meldrite$button;
        boolean previousResolved = meldrite$resolved;
        meldrite$button = player == meldrite$owner && NativeEnchantmentEvents.enchantAvailable(meldrite$owner)
                ? button : -1;
        meldrite$resolved = false;
        try {
            return original.call(player, button);
        } finally {
            meldrite$button = previousButton;
            meldrite$resolved = previousResolved;
        }
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/inventory/EnchantmentMenu;getEnchantmentList(Lnet/minecraft/world/item/ItemStack;II)Ljava/util/List;"),
            require = 2, allow = 2)
    private List<EnchantmentInstance> meldrite$selection(EnchantmentMenu menu, ItemStack item, int slot, int cost,
            Operation<List<EnchantmentInstance>> original,
            @Local(argsOnly = true) Level world, @Local(argsOnly = true) BlockPos position) {
        List<EnchantmentInstance> generated = original.call(menu, item, slot, cost);
        if (meldrite$preparing || meldrite$resolved || meldrite$button != slot
                || !(world instanceof ServerLevel serverWorld)) return generated;
        meldrite$resolved = true;
        long revision = meldrite$revision;
        meldrite$callback = true;
        try {
            return NativeEnchantmentEvents.enchant(menu, meldrite$owner, serverWorld, position, enchantSlots,
                    item, slot, costs, enchantClue, levelClue, generated, () -> meldrite$revision == revision);
        } finally {
            meldrite$callback = false;
        }
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V"), require = 2, allow = 2)
    private void meldrite$bookData(Container slots, int slot, ItemStack selected, Operation<Void> original) {
        ItemStack source = slots.getItem(slot);
        if (slots == enchantSlots && slot == 0 && source.is(Items.BOOK) && selected.is(Items.ENCHANTED_BOOK)) {
            NativeItemExtensions.apply(selected, NativeItemExtensions.read(source));
            if (slots.getItem(slot) != source) throw new IllegalStateException("ENCHANTMENT_SOURCE_CHANGED_DURING_CONVERSION");
        }
        original.call(slots, slot, selected);
    }
}
