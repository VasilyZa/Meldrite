package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeItemEntityEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemMergeEventsMixin {
    @Inject(method = "merge(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$merge(ItemEntity target, ItemStack targetStack, ItemEntity source,
            ItemStack sourceStack, CallbackInfo callback) {
        if (!NativeItemEntityEvents.merge(target, targetStack, source, sourceStack)) callback.cancel();
    }
}
