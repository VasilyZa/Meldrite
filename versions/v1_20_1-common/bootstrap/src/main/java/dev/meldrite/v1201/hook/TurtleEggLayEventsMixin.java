package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.animal.Turtle$TurtleLayEggGoal")
public abstract class TurtleEggLayEventsMixin {
    @Shadow @Final private Turtle turtle;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"), require = 1)
    private void meldrite$deferLaySound(Level world, Player player, BlockPos pos, SoundEvent sound,
            SoundSource source, float volume, float pitch, Operation<Void> original,
            @Share("meldrite$eggSound") LocalRef<Runnable> pendingSound) {
        if (!NativeNaturalBlockEvents.enabled(world)) original.call(world, player, pos, sound, source, volume, pitch);
        else pendingSound.set(() -> original.call(world, player, pos, sound, source, volume, pitch));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$lay(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Share("meldrite$eggSound") LocalRef<Runnable> pendingSound,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        var change = NativeEntityBlockEvents.change(turtle, world, pos, null, proposed,
                pos.below(), world.getBlockState(pos.below()));
        if (!change.unchanged() || !turtle.hasEgg() || !turtle.isLayingEgg()) {
            callback.cancel();
            return false;
        }
        Runnable sound = pendingSound.get();
        if (sound != null) sound.run();
        if (!change.unchanged() || !turtle.hasEgg() || !turtle.isLayingEgg()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, proposed, flags);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
