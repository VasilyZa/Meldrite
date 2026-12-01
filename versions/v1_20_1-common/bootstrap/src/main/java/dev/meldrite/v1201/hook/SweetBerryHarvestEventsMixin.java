package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeBlockHarvestEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SweetBerryBushBlock.class)
public abstract class SweetBerryHarvestEventsMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/SweetBerryBushBlock;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private void meldrite$harvest(Level world, BlockPos pos, ItemStack item, Operation<Void> original,
            @Local(argsOnly = true) Player actor, @Local(argsOnly = true) BlockState before,
            @Local(argsOnly = true) InteractionHand hand,
            @Share("meldrite$harvest") LocalRef<NativeBlockHarvestEvents.Harvest> pending,
            @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(world, pos, item);
            return;
        }
        var harvest = NativeBlockHarvestEvents.prepare(actor, world, pos, before,
                before.setValue(SweetBerryBushBlock.AGE, 1), hand, item,
                stack -> original.call(world, pos, stack), false);
        pending.set(harvest);
        if (!harvest.unchanged()) callback.setReturnValue(InteractionResult.SUCCESS);
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"), require = 1)
    private void meldrite$sound(Level world, Player player, BlockPos pos, SoundEvent sound,
            SoundSource source, float volume, float pitch, Operation<Void> original,
            @Share("meldrite$harvest") LocalRef<NativeBlockHarvestEvents.Harvest> pending) {
        var harvest = pending.get();
        if (harvest == null) original.call(world, player, pos, sound, source, volume, pitch);
        else harvest.sound(() -> original.call(world, player, pos, sound, source, volume, pitch));
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$harvest") LocalRef<NativeBlockHarvestEvents.Harvest> pending,
            @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        var harvest = pending.get();
        if (harvest == null) return original.call(world, pos, state, flags);
        boolean committed = harvest.commit(world, pos, state, flags, original);
        if (!committed) callback.setReturnValue(InteractionResult.SUCCESS);
        return committed;
    }
}
