package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerMenu.class)
public abstract class ContainerMenuPlayerDeathEventsMixin {
    @WrapOperation(method = "removed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;"),
            require = 1)
    private ItemEntity meldrite$ownDeathCursor(Player player, ItemStack stack, boolean random,
                                              Operation<ItemEntity> original) {
        if (!NativePlayerDeathEvents.menuClosing(player)) return original.call(player, stack, random);
        // Detach before copying: a platform copy or toss callback can throw or revive the player.
        ((AbstractContainerMenu) (Object) this).setCarried(ItemStack.EMPTY);
        NativePlayerDeathEvents.ownMenuItem(player, stack);
        return original.call(player, stack.copy(), random);
    }

    @WrapOperation(method = "clearContainer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;"),
            require = 1)
    private ItemEntity meldrite$ownRemovedDeathSlot(Player player, ItemStack stack, boolean random,
                                                   Operation<ItemEntity> original) {
        if (!NativePlayerDeathEvents.menuClosing(player)) return original.call(player, stack, random);
        // removeItemNoUpdate has already transferred this stack out of the closing container.
        NativePlayerDeathEvents.ownMenuItem(player, stack);
        return original.call(player, stack.copy(), random);
    }
}
