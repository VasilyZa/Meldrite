package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import dev.meldrite.v1201.compat.NativePlayerDeathInventoryAccess;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Inventory.class)
public abstract class InventoryPlayerDeathEventsMixin implements NativePlayerDeathInventoryAccess {
    @Shadow @Final private List<NonNullList<ItemStack>> compartments;

    @Override
    public List<NonNullList<ItemStack>> meldrite$playerDeathCompartments() {
        return compartments;
    }

    @WrapMethod(method = "dropAll", require = 1)
    private void meldrite$singleDeathDropPass(Operation<Void> original) {
        NativePlayerDeathEvents.dropAll((Inventory) (Object) this, original);
    }

    @WrapOperation(method = "dropAll", at = @At(value = "INVOKE",
            target = "Ljava/util/List;get(I)Ljava/lang/Object;", remap = false), require = 1)
    private Object meldrite$excludeVanishedSlot(List<?> list, int index, Operation<Object> original) {
        return NativePlayerDeathEvents.dropStack((Inventory) (Object) this, list, index,
                (ItemStack) original.call(list, index));
    }

    @WrapOperation(method = "dropAll", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"),
            require = 1)
    private ItemEntity meldrite$ownedDropCopy(Player player, ItemStack stack, boolean random, boolean trace,
                                             Operation<ItemEntity> original) {
        return NativePlayerDeathEvents.drop((Inventory) (Object) this, player, stack, random, trace, original);
    }

    @WrapOperation(method = "dropAll", at = @At(value = "INVOKE",
            target = "Ljava/util/List;set(ILjava/lang/Object;)Ljava/lang/Object;", remap = false), require = 1)
    private Object meldrite$deferSlotClear(List<?> list, int index, Object value, Operation<Object> original) {
        return NativePlayerDeathEvents.clearDropSlot((Inventory) (Object) this, list, index, value, original);
    }
}
