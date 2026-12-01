package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(ItemFrame.class)
public interface ItemFrameEntityPaperAccessMixin {
    @Accessor("dropChance") float meldrite$getDropChance();
    @Accessor("dropChance") void meldrite$setDropChance(float value);
    @Accessor("fixed") boolean meldrite$isFixed();
    @Accessor("fixed") void meldrite$setFixed(boolean value);
    @Invoker("setRotation") void meldrite$setRotation(int value, boolean updateNeighbours);
}
