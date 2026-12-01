package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeInventoryTransfers;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
public abstract class HopperInventoryEventsMixin {
    @WrapMethod(method = "tryMoveItems", require = 1)
    private static boolean meldrite$pushScope(Level world, BlockPos position, BlockState state,
            HopperBlockEntity source, BooleanSupplier pull, Operation<Boolean> original) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(world, position, state, source, pull);
        try (var scope = NativeInventoryTransfers.beginPush(source)) {
            return original.call(world, position, state, source, pull);
        }
    }

    // Forge narrows the source parameter and changes the invocation owner. Both paths use this transfer.
    @WrapOperation(method = "ejectItems", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/Container;removeItem(II)Lnet/minecraft/world/item/ItemStack;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;removeItem(II)Lnet/minecraft/world/item/ItemStack;")
    }, require = 1, allow = 1)
    private static ItemStack meldrite$push(@Coerce Container source, int slot, int amount,
            Operation<ItemStack> original, @Local(index = 4) Container destination,
            @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(source, slot, amount);
        var move = NativeInventoryTransfers.prepare(source, slot, destination, true);
        transfer.set(move);
        if (!move.offer().accepted()) {
            NativeInventoryTransfers.cooldown(source);
            callback.setReturnValue(false);
            return ItemStack.EMPTY;
        }
        if (move.offer().modified()) return move.offer().item();
        var extracted = original.call(source, slot, amount);
        move.extracted();
        return extracted;
    }

    @WrapOperation(method = "ejectItems", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;setItem(ILnet/minecraft/world/item/ItemStack;)V")
    }, require = 1, allow = 1)
    private static void meldrite$restorePush(@Coerce Container source, int slot, ItemStack item,
            Operation<Void> original, @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer) {
        var move = transfer.get();
        if (move == null || move.canRestore()) original.call(source, slot, item);
        transfer.set(null);
    }

    @WrapOperation(method = "tryTakeInItemFromSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/Container;removeItem(II)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack meldrite$pull(Container source, int slot, int amount, Operation<ItemStack> original,
            @Local(argsOnly = true) Hopper destination,
            @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(source, slot, amount);
        var move = NativeInventoryTransfers.prepare(source, slot, destination, false);
        transfer.set(move);
        if (!move.offer().accepted()) {
            NativeInventoryTransfers.cooldown(destination);
            callback.setReturnValue(false);
            return ItemStack.EMPTY;
        }
        if (move.offer().modified()) return move.offer().item();
        var extracted = original.call(source, slot, amount);
        move.extracted();
        return extracted;
    }

    @WrapOperation(method = "tryTakeInItemFromSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private static void meldrite$restorePull(Container source, int slot, ItemStack item,
            Operation<Void> original, @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer) {
        var move = transfer.get();
        if (move == null || move.canRestore()) original.call(source, slot, item);
    }

    @WrapMethod(method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/entity/item/ItemEntity;)Z", require = 1)
    private static boolean meldrite$pickup(Container destination, ItemEntity entity, Operation<Boolean> original) {
        return NativeInventoryTransfers.pickup(destination, entity, () -> original.call(destination, entity));
    }
}
