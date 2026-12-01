package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RespawnAnchorBlock.class)
public abstract class RespawnAnchorExplosionEventsMixin {
    @WrapMethod(method = "explode", require = 1)
    private void meldrite$source(BlockState state, Level world, BlockPos pos, Operation<Void> original) {
        if (!(world instanceof ServerLevel) || !NativeEntityExtensions.eventsAvailable()) {
            original.call(state, world, pos);
            return;
        }
        try (var source = NativeExplosionEvents.source(world, pos)) {
            original.call(state, world, pos);
        }
    }
}
