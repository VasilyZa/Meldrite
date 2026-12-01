package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeLivingPickup;
import net.minecraft.stats.Stat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class PlayerItemPickupMixin {
    @WrapMethod(method = "playerTouch")
    private void meldrite$pickup(Player player, Operation<Void> original) {
        NativeLivingPickup.pickup(player, (ItemEntity) (Object) this, () -> original.call(player));
    }

    @Inject(method = "playerTouch", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;pickupDelay:I", opcode = Opcodes.GETFIELD),
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;getCount()I", ordinal = 0)),
            cancellable = true, require = 1)
    private void meldrite$pickupEvents(Player player, CallbackInfo callback, @Local(ordinal = 0) ItemStack stack) {
        if (!NativeLivingPickup.playerPickup(player, (ItemEntity) (Object) this, stack)) callback.cancel();
    }

    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
    private boolean meldrite$added(Inventory inventory, ItemStack stack, Operation<Boolean> original,
            @Local(argsOnly = true) Player player) {
        boolean added = original.call(inventory, stack);
        NativeLivingPickup.playerInventoryAdded(player, (ItemEntity) (Object) this, stack);
        return added;
    }

    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;take(Lnet/minecraft/world/entity/Entity;I)V"), require = 1)
    private void meldrite$animation(Player player, Entity item, int count, Operation<Void> original) {
        var ground = (ItemEntity) (Object) this;
        int pickedUp = NativeLivingPickup.playerPickupCount(player, ground, count);
        if (NativeLivingPickup.flyAtPlayer(player, ground)) original.call(player, item, pickedUp);
    }

    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/stats/Stat;I)V"), require = 1)
    private void meldrite$statistics(Player player, Stat<?> statistic, int count, Operation<Void> original) {
        original.call(player, statistic,
                NativeLivingPickup.playerPickupCount(player, (ItemEntity) (Object) this, count));
    }
}
