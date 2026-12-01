package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.NeighborUpdater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NeighborUpdater.class)
public interface BlockPhysicsEventsMixin {
    @Inject(method = "executeUpdate", at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$physics(Level world, BlockState state, BlockPos pos, Block source,
            BlockPos sourcePos, boolean moving, CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.physics(world, pos, state, sourcePos)) callback.cancel();
    }
}
