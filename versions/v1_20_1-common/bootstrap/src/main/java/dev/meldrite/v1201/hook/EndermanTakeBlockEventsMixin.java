package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.monster.EnderMan$EndermanTakeBlockGoal")
public abstract class EndermanTakeBlockEventsMixin {
    @Shadow @Final private EnderMan enderman;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$take(Level world, BlockPos pos, boolean moving, Operation<Boolean> original,
            @Local BlockState before, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, moving);
        BlockState carried = enderman.getCarriedBlock();
        BlockState remaining = before.getFluidState().createLegacyBlock();
        var change = NativeEntityBlockEvents.change(enderman, world, pos, before, Blocks.AIR.defaultBlockState());
        if (!change.unchanged() || enderman.getCarriedBlock() != carried) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, moving);
        if (!written || !change.observation().applied(remaining) || !change.entityCurrent()
                || enderman.getCarriedBlock() != carried) callback.cancel();
        return written;
    }
}
