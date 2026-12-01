package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePistonEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PistonStructureResolver.class)
public abstract class PistonStructureResolverEventsMixin {
    @WrapOperation(method = "addBlockLine", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;isEmptyBlock(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$plannedHeadIsEmpty(Level world, BlockPos pos, Operation<Boolean> original) {
        return NativePistonEvents.planningEmpty((PistonStructureResolver) (Object) this, world, pos, original);
    }
}
