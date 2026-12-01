package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BambooSaplingBlock.class)
public abstract class BambooSaplingSpreadEventsMixin {
    @WrapOperation(method = "growBamboo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$spread(Level level, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockPos source) {
        if (!NativeNaturalBlockEvents.enabled(level)) return original.call(level, pos, proposed, flags);
        ServerLevel world = (ServerLevel) level;
        var observation = NativeNaturalBlockState.watch(world, pos, source);
        if (observation == null) return false;
        var change = NativeNaturalBlockEvents.spread(world, pos, proposed, flags, source, observation.sourceState());
        return change.unchanged() && original.call(level, pos, change.state(), flags);
    }
}
