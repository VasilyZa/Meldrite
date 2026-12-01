package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeBambooGrowth;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BambooStalkBlock.class)
public abstract class BambooStalkSpreadEventsMixin {
    @Inject(method = "growBamboo", at = @At("HEAD"), require = 1)
    private void meldrite$observe(BlockState state, Level level, BlockPos source, RandomSource random, int height,
            CallbackInfo callback, @Share("meldrite$bambooGrowth") LocalRef<NativeBambooGrowth> growth) {
        if (NativeNaturalBlockEvents.enabled(level)) {
            growth.set(new NativeBambooGrowth((ServerLevel) level, source, state));
        }
    }

    @WrapOperation(method = "growBamboo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            require = 3)
    private boolean meldrite$spread(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Share("meldrite$bambooGrowth") LocalRef<NativeBambooGrowth> growth,
            @Cancellable CallbackInfo callback) {
        var operation = growth.get();
        if (operation == null) return original.call(world, pos, proposed, flags);
        boolean accepted = operation.write(pos, proposed, flags, original);
        if (!accepted) callback.cancel();
        return accepted;
    }
}
