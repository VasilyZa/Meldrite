package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeInventoryTransfers;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DropperBlock.class)
public abstract class DropperInventoryEventsMixin {
    @WrapOperation(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/Container;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private ItemStack meldrite$move(Container source, Container destination, ItemStack item, Direction direction,
            Operation<ItemStack> original, @Local int slot,
            @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer,
            @Cancellable CallbackInfo callback) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(source, destination, item, direction);
        var move = NativeInventoryTransfers.prepare(source, slot, destination, true);
        transfer.set(move);
        if (!move.offer().accepted()) {
            callback.cancel();
            return item;
        }
        return original.call(source, destination, move.offer().item(), direction);
    }

    @WrapOperation(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/DispenserBlockEntity;setItem(ILnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private void meldrite$commit(DispenserBlockEntity source, int slot, ItemStack item, Operation<Void> original,
            @Share("meldrite$move") LocalRef<NativeInventoryTransfers.Move> transfer) {
        var move = transfer.get();
        if (move == null || !move.offer().modified() && move.sourceUnchanged()) original.call(source, slot, item);
    }
}
