package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FrostedIceBlock.class)
public abstract class FrostedIceFadeEventsMixin {
    @ModifyReturnValue(method = "slightlyMelt", at = @At("RETURN"), require = 1)
    private boolean meldrite$actuallyMelted(boolean melted, BlockState state, Level world, BlockPos pos) {
        if (!melted || !NativeNaturalBlockEvents.enabled(world)) return melted;
        ServerLevel serverWorld = (ServerLevel) world;
        NativeEntityExtensions.requireThread(serverWorld);
        if (!NativeNaturalBlockState.loaded(serverWorld, pos)) return false;
        // A cancelled melt must not start the neighboring-ice melt chain.
        return !world.getBlockState(pos).is(state.getBlock());
    }
}
