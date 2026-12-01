package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeLivingPickup;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Mob.class, Fox.class, Dolphin.class, Panda.class, Piglin.class, Raider.class, Pillager.class})
public abstract class LivingItemPickupMixin {
    @WrapMethod(method = "pickUpItem")
    private void meldrite$pickup(ItemEntity item, Operation<Void> original) {
        NativeLivingPickup.pickup((Mob) (Object) this, item, () -> original.call(item));
    }

    @Mixin(Mob.class)
    public abstract static class Equipment {
        @WrapOperation(method = "equipItemIfPossible", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/Mob;canHoldItem(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
        private boolean meldrite$equipment(Mob mob, ItemStack stack, Operation<Boolean> original,
                @Local EquipmentSlot slot) {
            return NativeLivingPickup.equipment(mob, stack, slot, original.call(mob, stack));
        }
    }

    @Mixin(Fox.class)
    public abstract static class FoxPickup {
        @WrapOperation(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/animal/Fox;canHoldItem(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
        private boolean meldrite$fox(Fox fox, ItemStack stack, Operation<Boolean> original,
                @Local(argsOnly = true) ItemEntity item) {
            return NativeLivingPickup.mobPickup(fox, item, Math.max(0, stack.getCount() - 1),
                    original.call(fox, stack), null);
        }

        @WrapOperation(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/animal/Fox;take(Lnet/minecraft/world/entity/Entity;I)V"), require = 1)
        private void meldrite$foxCount(Fox fox, net.minecraft.world.entity.Entity item, int count,
                Operation<Void> original) {
            original.call(fox, item, 1);
        }
    }

    @Mixin(Dolphin.class)
    public abstract static class DolphinPickup {
        @WrapOperation(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/animal/Dolphin;canHoldItem(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
        private boolean meldrite$dolphin(Dolphin dolphin, ItemStack stack, Operation<Boolean> original,
                @Local(argsOnly = true) ItemEntity item) {
            return NativeLivingPickup.mobPickup(dolphin, item, 0, original.call(dolphin, stack), null);
        }
    }

    @Mixin(Panda.class)
    public abstract static class PandaPickup {
        @Inject(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/animal/Panda;onItemPickup(Lnet/minecraft/world/entity/item/ItemEntity;)V"),
                cancellable = true, require = 1)
        private void meldrite$panda(ItemEntity item, CallbackInfo callback) {
            if (!NativeLivingPickup.mobPickup((Panda) (Object) this, item, 0, true, null)) callback.cancel();
        }
    }

    @Mixin({Villager.class, Allay.class})
    public abstract static class InventoryPickup {
        @WrapMethod(method = "pickUpItem")
        private void meldrite$pickup(ItemEntity item, Operation<Void> original) {
            NativeLivingPickup.pickup((Mob) (Object) this, item, () -> original.call(item));
        }

        @WrapMethod(method = "wantsToPickUp")
        private boolean meldrite$eligible(ItemStack stack, Operation<Boolean> original) {
            Mob mob = (Mob) (Object) this;
            NativeLivingPickup.inventoryEligibility(mob, stack, false);
            return NativeLivingPickup.inventoryEligibility(mob, stack, original.call(stack));
        }
    }

    @Mixin(SimpleContainer.class)
    public abstract static class InventoryCapacity {
        @Inject(method = "canAddItem", at = @At("RETURN"), cancellable = true, require = 1)
        private void meldrite$capacity(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
            callback.setReturnValue(NativeLivingPickup.inventoryCapacity(
                    (SimpleContainer) (Object) this, stack, callback.getReturnValueZ()));
        }
    }

    @Mixin(Piglin.class)
    public abstract static class PiglinPickup {
        @Inject(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/monster/piglin/Piglin;onItemPickup(Lnet/minecraft/world/entity/item/ItemEntity;)V"),
                cancellable = true, require = 1)
        private void meldrite$piglin(ItemEntity item, CallbackInfo callback) {
            ItemStack stack = item.getItem();
            int remaining = stack.is(Items.GOLD_NUGGET) ? 0 : Math.max(0, stack.getCount() - 1);
            Piglin piglin = (Piglin) (Object) this;
            if (!NativeLivingPickup.mobPickup(piglin, item, remaining, true, piglin.getInventory())) callback.cancel();
        }
    }

    @Mixin(Raider.class)
    public abstract static class RaiderPickup {
        @Inject(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/raid/Raider;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"),
                cancellable = true, require = 1)
        private void meldrite$banner(ItemEntity item, CallbackInfo callback) {
            if (!NativeLivingPickup.mobPickup((Raider) (Object) this, item, 0, true, null)) callback.cancel();
        }

        @WrapOperation(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/monster/PatrollingMonster;pickUpItem(Lnet/minecraft/world/entity/item/ItemEntity;)V"), require = 1)
        private void meldrite$superPickup(Raider mob, ItemEntity item, Operation<Void> original) {
            NativeLivingPickup.delegate(mob, item, () -> original.call(mob, item));
        }
    }

    @Mixin(Pillager.class)
    public abstract static class PillagerPickup {
        @Inject(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/monster/Pillager;onItemPickup(Lnet/minecraft/world/entity/item/ItemEntity;)V"),
                cancellable = true, require = 1)
        private void meldrite$inventory(ItemEntity item, CallbackInfo callback) {
            Pillager pillager = (Pillager) (Object) this;
            if (!NativeLivingPickup.inventoryPickup(pillager, item, pillager.getInventory())) callback.cancel();
        }

        @WrapOperation(method = "pickUpItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/monster/AbstractIllager;pickUpItem(Lnet/minecraft/world/entity/item/ItemEntity;)V"), require = 1)
        private void meldrite$superPickup(Pillager raider, ItemEntity item, Operation<Void> original) {
            NativeLivingPickup.delegate(raider, item, () -> original.call(raider, item));
        }
    }
}
