package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraftforge.fluids.FluidInteractionRegistry$InteractionInformation", remap = false)
public abstract class FluidInteractionEventsMixin {
    @Inject(method = "lambda$new$3", at = @At("HEAD"), require = 1)
    private static void meldrite$observe(Function<FluidState, BlockState> function, Level world, BlockPos pos,
            BlockPos neighbor, FluidState fluid, CallbackInfo callback,
            @Share("meldrite$fluidInteractionBefore") LocalRef<NativeNaturalBlockState.Watch> before) {
        if (NativeNaturalBlockEvents.enabled(world)) {
            before.set(NativeNaturalBlockState.watch((ServerLevel) world, pos, neighbor));
        }
    }

    @WrapOperation(method = "lambda$new$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            remap = true), require = 1)
    private static boolean meldrite$form(Level world, BlockPos pos, BlockState proposed, Operation<Boolean> original,
            @Share("meldrite$fluidInteractionBefore") LocalRef<NativeNaturalBlockState.Watch> before,
            @Cancellable CallbackInfo callback) {
        // Forge has already applied FluidPlaceBlockEvent and the registered interaction's state function.
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed);
        var watch = before.get();
        if (watch == null || !watch.unchanged()) {
            callback.cancel();
            return false;
        }
        var change = NativeNaturalBlockEvents.form(world, pos, watch.before(), proposed, 3, watch.source());
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
