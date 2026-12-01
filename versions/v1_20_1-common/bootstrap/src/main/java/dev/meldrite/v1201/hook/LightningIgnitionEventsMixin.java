package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.event.block.BlockIgniteEvent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightningBolt.class)
public abstract class LightningIgnitionEventsMixin {
    @WrapOperation(method = "spawnFire", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 2)
    private boolean meldrite$ignite(Level world, BlockPos pos, BlockState fire, Operation<Boolean> original,
            @Share("meldrite$placedFire") LocalBooleanRef placed) {
        boolean changed = NativeIgnitionEvents.allow(world, pos, BlockIgniteEvent.IgniteCause.LIGHTNING,
                (LightningBolt) (Object) this, null) && original.call(world, pos, fire);
        placed.set(changed);
        return changed;
    }

    @WrapOperation(method = "spawnFire", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LightningBolt;blocksSetOnFire:I"), require = 2)
    private void meldrite$countPlaced(LightningBolt lightning, int count, Operation<Void> original,
            @Share("meldrite$placedFire") LocalBooleanRef placed) {
        if (placed.get()) original.call(lightning, count);
    }
}
