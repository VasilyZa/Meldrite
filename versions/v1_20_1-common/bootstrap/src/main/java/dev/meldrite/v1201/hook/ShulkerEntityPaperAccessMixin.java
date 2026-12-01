package dev.meldrite.v1201.hook;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Shulker.class)
public interface ShulkerEntityPaperAccessMixin {
    @Invoker("getRawPeekAmount") int meldrite$getPeekAmount();
    @Invoker("setRawPeekAmount") void meldrite$setPeekAmount(int amount);
    @Invoker("setAttachFace") void meldrite$setAttachedFace(Direction face);
}
