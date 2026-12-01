package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeFurnaceEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceEventsMixin {
    @WrapMethod(method = "serverTick")
    private static void meldrite$tick(Level world, BlockPos pos, BlockState state,
            AbstractFurnaceBlockEntity furnace, Operation<Void> original) {
        if (!NativeFurnaceEvents.available(furnace)) {
            original.call(world, pos, state, furnace);
            return;
        }
        try (var tick = NativeFurnaceEvents.begin(furnace)) {
            original.call(world, pos, state, furnace);
        }
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;getBurnDuration(Lnet/minecraft/world/item/ItemStack;)I"),
            require = 1, allow = 1)
    private static int meldrite$fuel(AbstractFurnaceBlockEntity furnace, ItemStack fuel, Operation<Integer> original,
            @Share("meldrite$fuel") LocalRef<NativeFurnaceEvents.Fuel> decision) {
        var selected = NativeFurnaceEvents.fuel(furnace, fuel, original.call(furnace, fuel));
        decision.set(selected);
        return selected.duration();
    }

    @Inject(method = "serverTick", at = @At(value = "FIELD", target =
            "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;litTime:I",
            opcode = Opcodes.PUTFIELD, ordinal = 1), cancellable = true, require = 1, allow = 1)
    private static void meldrite$cancelFuel(Level world, BlockPos pos, BlockState state,
            AbstractFurnaceBlockEntity furnace, CallbackInfo callback,
            @Share("meldrite$fuel") LocalRef<NativeFurnaceEvents.Fuel> decision) {
        if (decision.get() != null && decision.get().abort()) callback.cancel();
    }

    // Covers Forge's direct remaining-item replacement as well as its shrink path.
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;isLit()Z", ordinal = 0),
            slice = @Slice(from = @At(value = "FIELD", target =
                    "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;litDuration:I", opcode = Opcodes.PUTFIELD)),
            require = 1, allow = 1)
    private static boolean meldrite$consumeFuel(boolean lit,
            @Share("meldrite$fuel") LocalRef<NativeFurnaceEvents.Fuel> decision) {
        return lit && (decision.get() == null || decision.get().consume());
    }

    @Inject(method = "serverTick", at = @At(value = "FIELD", target =
            "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;cookingProgress:I",
            opcode = Opcodes.GETFIELD, ordinal = 0), cancellable = true, require = 1, allow = 1)
    private static void meldrite$start(Level world, BlockPos pos, BlockState state,
            AbstractFurnaceBlockEntity furnace, CallbackInfo callback, @Local Recipe<?> recipe) {
        if (!NativeFurnaceEvents.start(furnace, recipe)) callback.cancel();
    }
}
