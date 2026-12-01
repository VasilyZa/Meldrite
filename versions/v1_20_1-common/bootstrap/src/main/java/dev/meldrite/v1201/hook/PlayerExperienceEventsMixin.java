package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeMendingEvents;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerExpCooldownChangeEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExperienceOrb.class)
public abstract class PlayerExperienceEventsMixin {
    @Invoker("durabilityToXp") public abstract int meldrite$durabilityToXp(int durability);

    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;giveExperiencePoints(I)V"), require = 1)
    private void meldrite$experience(Player player, int amount, Operation<Void> original) {
        if (player instanceof ServerPlayer && NativeEntityExtensions.eventsAvailable()
                && PlayerExpChangeEvent.getHandlerList().getRegisteredListeners().length != 0) {
            NativeEntityExtensions.requireThread(player);
            var event = new PlayerExpChangeEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                    NativeEntityExtensions.bukkit((ExperienceOrb) (Object) this), amount);
            Bukkit.getPluginManager().callEvent(event);
            amount = event.getAmount();
        }
        original.call(player, amount);
    }

    @WrapOperation(method = "playerTouch", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/player/Player;takeXpDelay:I", opcode = Opcodes.PUTFIELD), require = 1)
    private void meldrite$cooldown(Player player, int cooldown, Operation<Void> original) {
        if (player instanceof ServerPlayer && NativeEntityExtensions.eventsAvailable()
                && PlayerExpCooldownChangeEvent.getHandlerList().getRegisteredListeners().length != 0) {
            NativeEntityExtensions.requireThread(player);
            var event = new PlayerExpCooldownChangeEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                    cooldown, PlayerExpCooldownChangeEvent.ChangeReason.PICKUP_ORB);
            Bukkit.getPluginManager().callEvent(event);
            cooldown = event.getNewCooldown();
        }
        original.call(player, cooldown);
    }

    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;setDamageValue(I)V"), require = 1)
    private void meldrite$mend(ItemStack item, int damage, Operation<Void> original,
            @Local(argsOnly = true) Player player, @Local(argsOnly = true) int remainingExperience,
            @Local Map.Entry<EquipmentSlot, ItemStack> equipment,
            @Share("meldrite$mending") LocalRef<PlayerItemMendEvent> mending,
            @Cancellable CallbackInfoReturnable<Integer> callback) {
        if (!(player instanceof ServerPlayer serverPlayer) || !NativeEntityExtensions.eventsAvailable()
                || PlayerItemMendEvent.getHandlerList().getRegisteredListeners().length == 0) {
            original.call(item, damage);
            return;
        }
        var event = NativeMendingEvents.dispatch(serverPlayer, (ExperienceOrb) (Object) this, item,
                equipment.getKey(), item.getDamageValue() - damage, this::meldrite$durabilityToXp);
        mending.set(event);
        if (event.isCancelled() || serverPlayer.getItemBySlot(equipment.getKey()) != item || player.isRemoved()) {
            callback.setReturnValue(remainingExperience);
            return;
        }
        original.call(item, item.getDamageValue() - event.getRepairAmount());
    }

    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;durabilityToXp(I)I"), require = 1)
    private int meldrite$mendingCost(ExperienceOrb orb, int durability, Operation<Integer> original,
            @Share("meldrite$mending") LocalRef<PlayerItemMendEvent> mending,
            @Local(argsOnly = true) int remainingExperience, @Cancellable CallbackInfoReturnable<Integer> callback) {
        var event = mending.get();
        if (event == null) return original.call(orb, durability);
        int consumed = event.getConsumedExperience();
        // A listener can decline repair without cancelling. Leave XP for the pickup path
        // instead of recursing forever over the same unrepaired equipment.
        if (event.getRepairAmount() <= 0 && consumed <= 0) callback.setReturnValue(remainingExperience);
        return consumed;
    }

    @Mixin(ServerPlayer.class)
    public abstract static class LevelChange {
        @Unique private int meldrite$previousLevel = -1;

        @Inject(method = "doTick", at = @At("HEAD"), require = 1)
        private void meldrite$initialLevel(CallbackInfo callback) {
            if (meldrite$previousLevel == -1) meldrite$previousLevel = ((ServerPlayer) (Object) this).experienceLevel;
        }

        @Inject(method = "doTick", at = @At("TAIL"), require = 1)
        private void meldrite$levelChanged(CallbackInfo callback) {
            var player = (ServerPlayer) (Object) this;
            int previous = meldrite$previousLevel;
            meldrite$previousLevel = player.experienceLevel;
            if (previous == player.experienceLevel || !NativeEntityExtensions.eventsAvailable()
                    || PlayerLevelChangeEvent.getHandlerList().getRegisteredListeners().length == 0) return;
            NativeEntityExtensions.requireThread(player);
            Bukkit.getPluginManager().callEvent(new PlayerLevelChangeEvent(
                    (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player), previous, player.experienceLevel));
        }
    }
}
