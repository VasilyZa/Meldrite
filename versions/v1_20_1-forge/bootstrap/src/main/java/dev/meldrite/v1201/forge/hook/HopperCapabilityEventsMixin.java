package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.ForgeInventoryTransfers;
import dev.meldrite.v1201.compat.NativeInventoryTransfers;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
public abstract class HopperCapabilityEventsMixin {
    @WrapOperation(method = "ejectItems", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/items/VanillaInventoryCodeHooks;insertHook(Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Z"), require = 1)
    private static boolean meldrite$capabilityPush(HopperBlockEntity source, Operation<Boolean> original,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeInventoryTransfers.moveEvents()) return original.call(source);
        var attempt = ForgeInventoryTransfers.insert(source, () -> original.call(source));
        if (attempt.rejected()) callback.setReturnValue(false);
        return attempt.moved();
    }
}
