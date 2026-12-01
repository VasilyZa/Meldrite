package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeFoodEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerFoodLevelEventsMixin {
    @WrapMethod(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;",
            require = 1)
    private ItemStack meldrite$eatOnce(Level level, ItemStack item, Operation<ItemStack> original) {
        return NativeFoodEvents.withItemEating((Player) (Object) this, level, item, original);
    }

    @Inject(method = "eat", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lnet/minecraft/stats/Stats;ITEM_USED:Lnet/minecraft/stats/StatType;"),
            cancellable = true, require = 1)
    private void meldrite$stillEating(Level level, ItemStack item, CallbackInfoReturnable<ItemStack> callback) {
        var player = (Player) (Object) this;
        if (NativeFoodEvents.itemInterrupted(player, item)) {
            callback.setReturnValue(NativeFoodEvents.interruptedItemResult(player, item));
        }
    }
}
