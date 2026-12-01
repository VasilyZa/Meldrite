package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BedBlock.class)
public abstract class BedExplosionEventsMixin {
    @WrapMethod(method = "use", require = 1)
    private InteractionResult meldrite$source(BlockState state, Level world, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        if (!(world instanceof ServerLevel) || !NativeEntityExtensions.eventsAvailable()
                || BedBlock.canSetSpawn(world)) return original.call(state, world, pos, player, hand, hit);
        BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD
                ? pos : pos.relative(state.getValue(BedBlock.FACING));
        try (var source = NativeExplosionEvents.source(world, head)) {
            return original.call(state, world, pos, player, hand, hit);
        }
    }
}
