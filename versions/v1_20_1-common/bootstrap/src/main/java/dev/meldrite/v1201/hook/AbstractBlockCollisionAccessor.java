package dev.meldrite.v1201.hook;

import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BlockBehaviour.class)
public interface AbstractBlockCollisionAccessor {
    @Accessor("hasCollision") boolean meldrite$isCollidable();
}
