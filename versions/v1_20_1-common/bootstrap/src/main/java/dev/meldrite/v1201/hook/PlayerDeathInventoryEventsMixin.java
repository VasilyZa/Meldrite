package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class PlayerDeathInventoryEventsMixin {
    @WrapOperation(method = "dropEquipment", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"),
            require = 1)
    private boolean meldrite$collectKeptInventory(GameRules rules, GameRules.Key<GameRules.BooleanValue> key,
                                                 Operation<Boolean> original) {
        return NativePlayerDeathEvents.keepInventoryForLoot((Player) (Object) this, original.call(rules, key));
    }

    @WrapOperation(method = "destroyVanishingCursedItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;removeItemNoUpdate(I)Lnet/minecraft/world/item/ItemStack;"),
            require = 1)
    private ItemStack meldrite$deferVanishing(Inventory inventory, int slot, Operation<ItemStack> original) {
        return NativePlayerDeathEvents.vanishing(inventory, slot, original);
    }
}
