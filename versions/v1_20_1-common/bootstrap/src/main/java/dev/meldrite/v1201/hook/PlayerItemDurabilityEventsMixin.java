package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class PlayerItemDurabilityEventsMixin {
    @Inject(method = "hurt", at = @At(value = "FIELD",
            target = "Lnet/minecraft/advancements/CriteriaTriggers;ITEM_DURABILITY_CHANGED:Lnet/minecraft/advancements/critereon/ItemDurabilityTrigger;"),
            cancellable = true, require = 1)
    private void meldrite$damage(int amount, RandomSource random, ServerPlayer player, CallbackInfoReturnable<Boolean> callback,
            @Local(argsOnly = true, ordinal = 0) LocalIntRef damage) {
        if (!NativeEntityExtensions.eventsAvailable()
                || PlayerItemDamageEvent.getHandlerList().getRegisteredListeners().length == 0) return;
        NativeEntityExtensions.requireThread(player);
        var event = new PlayerItemDamageEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                CraftItemStack.asCraftMirror((ItemStack) (Object) this), damage.get());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || event.getDamage() != damage.get()) player.inventoryMenu.sendAllDataToRemote();
        if (event.isCancelled() || event.getDamage() == 0) callback.setReturnValue(false);
        else damage.set(event.getDamage());
    }

    @Inject(method = "hurtAndBreak", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"), require = 1)
    private <T extends LivingEntity> void meldrite$broken(int damage, T entity, Consumer<T> onBroken, CallbackInfo callback) {
        var item = (ItemStack) (Object) this;
        if (item.getCount() != 1 || !(entity instanceof ServerPlayer player) || !NativeEntityExtensions.eventsAvailable()
                || PlayerItemBreakEvent.getHandlerList().getRegisteredListeners().length == 0) return;
        NativeEntityExtensions.requireThread(player);
        Bukkit.getPluginManager().callEvent(new PlayerItemBreakEvent(
                (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player), CraftItemStack.asCraftMirror(item)));
    }
}
