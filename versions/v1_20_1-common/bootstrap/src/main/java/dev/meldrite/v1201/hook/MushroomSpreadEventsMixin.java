package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MushroomBlock.class)
public abstract class MushroomSpreadEventsMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), require = 1)
    private void meldrite$source(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback, @Share("meldrite$mushroomSource") LocalRef<NativeNaturalBlockState.Watch> source) {
        if (NativeNaturalBlockEvents.enabled(world)) source.set(NativeNaturalBlockState.watch(world, pos, pos));
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$spread(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original,
            @Share("meldrite$mushroomSource") LocalRef<NativeNaturalBlockState.Watch> source) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        // The native search moves its position argument while choosing an empty destination.
        var observation = source.get();
        if (observation == null || !observation.unchanged()) return false;
        var change = NativeNaturalBlockEvents.spread(world, pos, proposed, flags,
                observation.target(), observation.before());
        return change.unchanged() && original.call(world, pos, change.state(), flags);
    }
}
