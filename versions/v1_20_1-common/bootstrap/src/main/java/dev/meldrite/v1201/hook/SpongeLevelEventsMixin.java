package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeSpongeEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Applies the accepted snapshot inside the retained native removal and destruction methods. */
@Mixin(Level.class)
public abstract class SpongeLevelEventsMixin {
    @WrapMethod(method = "removeBlock", require = 1)
    private boolean meldrite$spongeRemoveCall(BlockPos pos, boolean moving, Operation<Boolean> original) {
        return NativeSpongeEvents.removalCall((Level) (Object) this, pos, moving, original);
    }

    @WrapMethod(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", require = 1)
    private boolean meldrite$spongeDestroyCall(BlockPos pos, boolean drop, Entity source, int depth,
            Operation<Boolean> original) {
        return NativeSpongeEvents.destructionCall((Level) (Object) this, pos, drop, source, depth, original);
    }

    @WrapOperation(method = "removeBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$spongeRemovalState(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original) {
        return NativeSpongeEvents.removalWrite(world, pos, state, flags, original);
    }

    @WrapOperation(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z"), require = 1)
    private boolean meldrite$spongeDestroyedState(Level world, BlockPos pos, BlockState state, int flags, int depth,
            Operation<Boolean> original) {
        return NativeSpongeEvents.destructionWrite(world, pos, state, flags, depth, original);
    }
}
