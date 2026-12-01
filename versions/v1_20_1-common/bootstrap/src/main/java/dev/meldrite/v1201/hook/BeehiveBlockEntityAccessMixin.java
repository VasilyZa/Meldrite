package dev.meldrite.v1201.hook;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BeehiveBlockEntity.class)
public interface BeehiveBlockEntityAccessMixin {
    @Accessor("savedFlowerPos") BlockPos meldrite$flower();
    @Accessor("savedFlowerPos") void meldrite$flower(BlockPos value);
    @Invoker("releaseAllOccupants") List<Entity> meldrite$tryReleaseBee(BlockState state, BeehiveBlockEntity.BeeReleaseStatus releaseState);
}
