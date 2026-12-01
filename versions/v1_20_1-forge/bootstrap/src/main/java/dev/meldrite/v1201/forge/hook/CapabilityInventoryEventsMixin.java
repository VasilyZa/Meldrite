package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.ForgeInventoryTransfers;
import dev.meldrite.v1201.compat.ForgeItemHandlerInventory;
import dev.meldrite.v1201.compat.NativeInventoryTransfers;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds events at Forge's selected transfer sites while retaining its native handler algorithms. */
@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
public abstract class CapabilityInventoryEventsMixin {
    @WrapOperation(method = "lambda$insertHook$2", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;removeItem(II)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack meldrite$push(HopperBlockEntity source, int slot, int amount,
            Operation<ItemStack> original, @Local(argsOnly = true) Pair<IItemHandler, Object> provider,
            @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(source, slot, amount);
        var side = source.getBlockState().getValue(HopperBlock.FACING).getOpposite();
        var destination = ForgeInventoryTransfers.binding(provider, side);
        var move = NativeInventoryTransfers.prepare(source, slot, destination.identity(),
                ForgeItemHandlerInventory.create(destination), true, destination::current);
        transfer.set(move);
        if (!move.offer().accepted()) {
            ForgeInventoryTransfers.rejectInsertion(source);
            callback.setReturnValue(false);
            return ItemStack.EMPTY;
        }
        if (move.offer().modified()) return move.offer().item();
        var extracted = original.call(source, slot, amount);
        move.extracted();
        return extracted;
    }

    @WrapOperation(method = "lambda$insertHook$2", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;setItem(ILnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private static void meldrite$restorePush(HopperBlockEntity source, int slot, ItemStack item,
            Operation<Void> original, @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer) {
        var move = transfer.get();
        if (move == null || move.canRestore()) original.call(source, slot, item);
        transfer.set(null);
    }

    @WrapOperation(method = "lambda$dropperInsertHook$1", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/items/VanillaInventoryCodeHooks;putStackInInventoryAllSlots(Lnet/minecraft/world/level/block/entity/BlockEntity;Ljava/lang/Object;Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack meldrite$dropper(BlockEntity source, Object owner, IItemHandler handler, ItemStack item,
            Operation<ItemStack> original, @Local(argsOnly = true) int slot,
            @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(source, owner, handler, item);
        var side = source.getBlockState().getValue(DropperBlock.FACING).getOpposite();
        var destination = new ForgeInventoryTransfers.Binding((BlockEntity) owner, handler, side);
        var move = NativeInventoryTransfers.prepare((Container) source, slot, destination.identity(),
                ForgeItemHandlerInventory.create(destination), true, destination::current);
        transfer.set(move);
        if (!move.offer().accepted()) {
            callback.setReturnValue(false);
            return item;
        }
        return original.call(source, owner, handler, move.offer().item());
    }

    @WrapOperation(method = "lambda$dropperInsertHook$1", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/block/entity/DispenserBlockEntity;setItem(ILnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private static void meldrite$commitDropper(DispenserBlockEntity source, int slot, ItemStack item,
            Operation<Void> original, @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer) {
        var move = transfer.get();
        if (move == null || !move.offer().modified() && move.sourceUnchanged()) original.call(source, slot, item);
    }

    @WrapOperation(method = "lambda$extractHook$0", remap = false, at = @At(value = "INVOKE", remap = false, ordinal = 1,
            target = "Lnet/minecraftforge/items/IItemHandler;extractItem(IIZ)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack meldrite$pull(IItemHandler handler, int slot, int amount, boolean simulate,
            Operation<ItemStack> original, @Local(argsOnly = true) Hopper destination,
            @Local(argsOnly = true) Pair<IItemHandler, Object> provider,
            @Local(ordinal = 1) int destinationSlot,
            @Local(ordinal = 0) ItemStack offered,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (simulate || !NativeInventoryTransfers.moveEvents()) return original.call(handler, slot, amount, simulate);
        var source = ForgeInventoryTransfers.binding(provider, Direction.DOWN);
        var reference = destination.getItem(destinationSlot);
        var destinationSnapshot = reference.copy();
        var destinationCurrent = NativeInventoryTransfers.checkpoint(destination);
        var sourceSnapshot = handler.getStackInSlot(slot).copy();
        var offer = NativeInventoryTransfers.offer(source.identity(), ForgeItemHandlerInventory.create(source),
                destination, NativeInventoryTransfers.inventory(destination), offered, false,
                () -> destinationCurrent.getAsBoolean() && source.unchanged(slot, sourceSnapshot)
                        && ItemStack.matches(handler.extractItem(slot, amount, true), offered)
                        && destination.getItem(destinationSlot) == reference && ItemStack.matches(reference, destinationSnapshot));
        if (!offer.accepted()) {
            NativeInventoryTransfers.cooldown(destination);
            callback.setReturnValue(false);
            return ItemStack.EMPTY;
        }
        if (offer.modified()) {
            int count = offer.item().getCount();
            var remaining = HopperBlockEntity.addItem(null, destination, offer.item(), Direction.UP);
            callback.setReturnValue(remaining.getCount() < count);
            return ItemStack.EMPTY;
        }
        var extracted = original.call(handler, slot, amount, false);
        if (extracted.isEmpty()) callback.setReturnValue(false);
        return extracted;
    }
}
