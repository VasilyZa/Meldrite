package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePistonEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockEventsMixin {
    @Shadow @Final private boolean isSticky;
    @Shadow private boolean getNeighborSignal(SignalGetter world, BlockPos pos, Direction facing) {
        throw new AssertionError();
    }

    @WrapMethod(method = "triggerEvent", require = 1)
    private boolean meldrite$pistonAction(BlockState state, Level world, BlockPos pos, int type, int data,
            Operation<Boolean> original) {
        if (!NativePistonEvents.enabled(world) || type < 0 || type > 2) {
            return original.call(state, world, pos, type, data);
        }
        try (var scope = NativePistonEvents.begin((PistonBaseBlock) (Object) this, (ServerLevel) world,
                pos, state, type, data, isSticky)) {
            return scope.entered() && original.call(state, world, pos, type, data);
        }
    }

    @Inject(method = "triggerEvent", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/block/piston/PistonBaseBlock;moveBlocks(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Z"),
            cancellable = true, require = 1)
    private void meldrite$beforeExtension(BlockState state, Level world, BlockPos pos, int type, int data,
            CallbackInfoReturnable<Boolean> callback) {
        if (!NativePistonEvents.prepare(world, pos,
                () -> getNeighborSignal(world, pos, state.getValue(PistonBaseBlock.FACING)))) {
            callback.setReturnValue(false);
        }
    }

    // This precedes finalTick as well as the replacement of the retracting base.
    @Inject(method = "triggerEvent", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"),
            cancellable = true, require = 1)
    private void meldrite$beforeRetraction(BlockState state, Level world, BlockPos pos, int type, int data,
            CallbackInfoReturnable<Boolean> callback) {
        if (!NativePistonEvents.prepare(world, pos,
                () -> getNeighborSignal(world, pos, state.getValue(PistonBaseBlock.FACING)))) {
            callback.setReturnValue(false);
        }
    }

    @WrapOperation(method = "triggerEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonBaseBlock;isPushable(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;ZLnet/minecraft/core/Direction;)Z"),
            require = 1)
    private boolean meldrite$reusePullEligibility(BlockState state, Level world, BlockPos target, Direction movement,
            boolean destroy, Direction facing, Operation<Boolean> original) {
        return NativePistonEvents.pullable(state, world, target, movement, destroy, facing, original);
    }

    @WrapOperation(method = "triggerEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getPistonPushReaction()Lnet/minecraft/world/level/material/PushReaction;"),
            require = 1)
    private PushReaction meldrite$reusePullReaction(BlockState state, Operation<PushReaction> original) {
        return NativePistonEvents.pullReaction(state, original);
    }

    @Inject(method = "moveBlocks", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$validateMovement(Level world, BlockPos pos, Direction facing, boolean extending,
            CallbackInfoReturnable<Boolean> callback) {
        if (!NativePistonEvents.readyToMove(world, pos, facing, extending)) callback.setReturnValue(false);
    }

    @WrapOperation(method = "moveBlocks", at = @At(value = "NEW",
            target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/piston/PistonStructureResolver;"),
            require = 1)
    private PistonStructureResolver meldrite$reuseResolver(Level world, BlockPos pos, Direction facing,
            boolean extending, Operation<PistonStructureResolver> original) {
        return NativePistonEvents.movementResolver(world, pos, facing, extending, original);
    }

    @WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"), require = 1)
    private boolean meldrite$reuseResolution(PistonStructureResolver resolver, Operation<Boolean> original) {
        return NativePistonEvents.resolveMovement(resolver, original);
    }
}
