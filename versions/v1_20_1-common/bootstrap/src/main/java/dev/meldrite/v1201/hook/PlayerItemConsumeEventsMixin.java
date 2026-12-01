package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeFoodEvents;
import dev.meldrite.v1201.compat.NativeItemConsumption;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class PlayerItemConsumeEventsMixin {
    @Unique private long meldrite$consumptionRevision;
    @Unique private NativeItemConsumption meldrite$activeConsumption;

    @WrapMethod(method = "completeUsingItem", require = 1)
    private void meldrite$completeOnce(Operation<Void> original) {
        var previous = meldrite$activeConsumption;
        if (previous != null && previous.revision() == meldrite$consumptionRevision && previous.sameUse()) return;
        try (var foodConsumption = NativeFoodEvents.beginConsumption((LivingEntity) (Object) this,
                meldrite$consumptionRevision)) {
            original.call();
        } finally {
            meldrite$activeConsumption = previous;
        }
    }

    @Inject(method = "startUsingItem", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;useItem:Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private void meldrite$useStarted(InteractionHand hand, CallbackInfo callback) {
        ++meldrite$consumptionRevision;
    }

    @Inject(method = "stopUsingItem", at = @At("HEAD"), require = 1)
    private void meldrite$useStopped(CallbackInfo callback) {
        ++meldrite$consumptionRevision;
    }

    @Inject(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;triggerItemUseEffects(Lnet/minecraft/world/item/ItemStack;I)V"),
            cancellable = true, require = 1)
    private void meldrite$consume(CallbackInfo callback,
            @Share("meldrite$consumption") LocalRef<NativeItemConsumption> consumption) {
        if (!((Object) this instanceof ServerPlayer player) || !NativeEntityExtensions.eventsAvailable()
                || (PlayerItemConsumeEvent.getHandlerList().getRegisteredListeners().length == 0
                && FoodLevelChangeEvent.getHandlerList().getRegisteredListeners().length == 0)) return;
        var attempt = NativeItemConsumption.prepare(player, ++meldrite$consumptionRevision);
        meldrite$activeConsumption = attempt;
        Bukkit.getPluginManager().callEvent(attempt.event());
        if (attempt.revision() != meldrite$consumptionRevision || !attempt.sameUse() || !attempt.unchangedInventory()) {
            if (attempt.revision() == meldrite$consumptionRevision && attempt.sameUse()) player.stopUsingItem();
            attempt.resynchronize();
            callback.cancel();
            return;
        }
        if (attempt.event().isCancelled()) {
            player.stopUsingItem();
            attempt.resynchronize();
            callback.cancel();
            return;
        }
        consumption.set(attempt);
    }

    @Inject(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"),
            cancellable = true, require = 1)
    private void meldrite$stillUsingSelectedItem(CallbackInfo callback,
            @Share("meldrite$consumption") LocalRef<NativeItemConsumption> consumption) {
        var attempt = consumption.get();
        if (attempt != null && (attempt.revision() != meldrite$consumptionRevision
                || !attempt.sameUse() || !attempt.unchangedInventory())) {
            if (attempt.revision() == meldrite$consumptionRevision && attempt.sameUse()) attempt.player().stopUsingItem();
            attempt.resynchronize();
            callback.cancel();
        }
    }

    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1)
    private ItemStack meldrite$selectedItem(ItemStack item, Level level, LivingEntity entity, Operation<ItemStack> original,
            @Share("meldrite$consumption") LocalRef<NativeItemConsumption> consumption) {
        var attempt = consumption.get();
        return original.call(attempt == null ? item : attempt.consumedItem(), level, entity);
    }

    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private void meldrite$commitItem(LivingEntity entity, InteractionHand hand, ItemStack item, Operation<Void> original,
            @Share("meldrite$consumption") LocalRef<NativeItemConsumption> consumption,
            @Share("meldrite$consumptionOutput") LocalRef<ItemStack> output) {
        var attempt = consumption.get();
        if (attempt == null) {
            if (!NativeFoodEvents.consumptionInterrupted(entity)) original.call(entity, hand, item);
            return;
        }
        if (!NativeFoodEvents.consumptionInterrupted(entity)
                && attempt.revision() == meldrite$consumptionRevision && attempt.sameUse()
                && entity.getItemInHand(hand) == attempt.original()) {
            original.call(entity, hand, item);
            output.set(entity.getItemInHand(hand));
        }
    }

    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;stopUsingItem()V"), require = 1)
    private void meldrite$replacement(LivingEntity entity, Operation<Void> original,
            @Share("meldrite$consumption") LocalRef<NativeItemConsumption> consumption,
            @Share("meldrite$consumptionOutput") LocalRef<ItemStack> output) {
        var attempt = consumption.get();
        if (attempt == null) {
            if (!NativeFoodEvents.consumptionUseChanged(entity, meldrite$consumptionRevision)) original.call(entity);
            return;
        }
        // A callback may have begun a new use action while the original item finished.
        if (attempt.revision() == meldrite$consumptionRevision && attempt.sameUse()) {
            var replacement = attempt.event().getReplacement();
            var expected = output.get() == null ? attempt.original() : output.get();
            if (!NativeFoodEvents.consumptionInterrupted(entity)
                    && replacement != null && entity.getItemInHand(attempt.hand()) == expected) {
                entity.setItemInHand(attempt.hand(), CraftItemStack.asNMSCopy(replacement));
            }
            original.call(entity);
        }
        attempt.resynchronize();
    }
}
