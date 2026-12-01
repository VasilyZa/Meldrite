package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeLootGenerateEvents;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LootTable.class)
public abstract class LootTableGenerateEventMixin {
    @WrapMethod(method = "fill", require = 1)
    private void meldrite$fillScope(Container inventory, LootParams parameters, long seed, Operation<Void> original) {
        NativeLootGenerateEvents.withFill((LootTable) (Object) this, inventory,
                () -> original.call(inventory, parameters, seed));
    }

    @Inject(method = "fill", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/loot/LootContext;getRandom()Lnet/minecraft/util/RandomSource;"),
            cancellable = true, require = 1, allow = 1)
    private void meldrite$generatedLoot(Container inventory, LootParams parameters, long seed, CallbackInfo callback,
                                        @Local LootContext context, @Local ObjectArrayList<ItemStack> loot) {
        if (!NativeLootGenerateEvents.generate((LootTable) (Object) this, inventory, context, loot)) {
            callback.cancel();
        }
    }
}
