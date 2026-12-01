package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RedStoneOreBlock.class)
public abstract class RedStoneOreEventsMixin {
    @WrapOperation(method = "stepOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/RedStoneOreBlock;interact(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"), require = 1)
    private void meldrite$step(BlockState before, Level world, BlockPos pos, Operation<Void> original,
            @Local(argsOnly = true) Entity entity) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(before, world, pos);
            return;
        }
        var interaction = NativeEntityBlockEvents.interact(entity, world, pos, before);
        if (interaction.unchanged()) meldrite$activate(before, world, pos, entity, original);
    }

    @WrapOperation(method = {"attack", "use"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/RedStoneOreBlock;interact(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"), require = 2)
    private void meldrite$player(BlockState before, Level world, BlockPos pos, Operation<Void> original,
            @Local(argsOnly = true) Player entity) {
        meldrite$activate(before, world, pos, entity, original);
    }

    @Unique
    private static void meldrite$activate(BlockState before, Level world, BlockPos pos, Entity entity,
            Operation<Void> original) {
        if (NativeNaturalBlockEvents.enabled(world) && !before.getValue(RedStoneOreBlock.LIT)) {
            var change = NativeEntityBlockEvents.change(entity, world, pos, before,
                    before.setValue(RedStoneOreBlock.LIT, true));
            if (!change.unchanged()) return;
        }
        original.call(before, world, pos);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$fade(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before) {
        var change = NativeNaturalBlockEvents.fade(world, pos, before, proposed, flags);
        return change.unchanged() && original.call(world, pos, change.state(), flags);
    }
}
