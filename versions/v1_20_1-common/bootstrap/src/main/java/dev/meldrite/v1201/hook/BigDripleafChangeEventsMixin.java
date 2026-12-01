package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Tilt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BigDripleafBlock.class)
public abstract class BigDripleafChangeEventsMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BigDripleafBlock;setTiltAndScheduleTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/properties/Tilt;Lnet/minecraft/sounds/SoundEvent;)V"), require = 1)
    private void meldrite$step(BigDripleafBlock block, BlockState before, Level world, BlockPos pos,
            Tilt tilt, SoundEvent sound, Operation<Void> original, @Local(argsOnly = true) Entity entity) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(block, before, world, pos, tilt, sound);
            return;
        }
        var interaction = NativeEntityBlockEvents.interact(entity, world, pos, before);
        if (!interaction.unchanged()) return;
        var change = NativeEntityBlockEvents.change(entity, world, pos, before,
                before.setValue(BlockStateProperties.TILT, tilt));
        if (change.unchanged() && interaction.unchanged()) original.call(block, before, world, pos, tilt, sound);
    }

    @WrapOperation(method = "onProjectileHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BigDripleafBlock;setTiltAndScheduleTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/properties/Tilt;Lnet/minecraft/sounds/SoundEvent;)V"), require = 1)
    private void meldrite$hit(BigDripleafBlock block, BlockState before, Level world, BlockPos pos,
            Tilt tilt, SoundEvent sound, Operation<Void> original, @Local(argsOnly = true) Projectile entity) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(block, before, world, pos, tilt, sound);
            return;
        }
        var change = NativeEntityBlockEvents.change(entity, world, pos, before,
                before.setValue(BlockStateProperties.TILT, tilt));
        if (change.unchanged()) original.call(block, before, world, pos, tilt, sound);
    }

    @WrapOperation(method = "setTiltAndScheduleTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BigDripleafBlock;setTilt(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/properties/Tilt;)V"), require = 1)
    private void meldrite$commit(BlockState before, Level world, BlockPos pos, Tilt tilt,
            Operation<Void> original, @Cancellable CallbackInfo callback) {
        original.call(before, world, pos, tilt);
        if (NativeNaturalBlockEvents.enabled(world)
                && !NativeNaturalBlockState.matches(world, pos, before.setValue(BlockStateProperties.TILT, tilt))) {
            callback.cancel();
        }
    }

    @WrapOperation(method = "resetTilt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BigDripleafBlock;setTilt(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/properties/Tilt;)V"), require = 1)
    private static void meldrite$reset(BlockState before, Level world, BlockPos pos, Tilt tilt,
            Operation<Void> original, @Cancellable CallbackInfo callback) {
        original.call(before, world, pos, tilt);
        if (NativeNaturalBlockEvents.enabled(world)
                && !NativeNaturalBlockState.matches(world, pos, before.setValue(BlockStateProperties.TILT, tilt))) {
            callback.cancel();
        }
    }

    @WrapOperation(method = "setTilt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$vibration(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Cancellable CallbackInfo callback) {
        boolean changed = original.call(world, pos, state, flags);
        if (NativeNaturalBlockEvents.enabled(world)
                && (!changed || !NativeNaturalBlockState.matches(world, pos, state))) callback.cancel();
        return changed;
    }
}
