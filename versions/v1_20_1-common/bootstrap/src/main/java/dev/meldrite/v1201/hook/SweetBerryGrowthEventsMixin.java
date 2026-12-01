package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SweetBerryBushBlock.class)
public abstract class SweetBerryGrowthEventsMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;gameEvent(Lnet/minecraft/world/level/gameevent/GameEvent;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V"), require = 1)
    private void meldrite$acceptedState(ServerLevel world, GameEvent event, BlockPos pos,
            GameEvent.Context context, Operation<Void> original) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(world, event, pos, context);
            return;
        }
        original.call(world, event, pos, GameEvent.Context.of(world.getBlockState(pos)));
    }
}
