package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Vindicator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Vindicator.class)
public interface VindicatorEntityPaperAccessMixin {
    @Accessor("isJohnny") boolean meldrite$isJohnny();
    @Accessor("isJohnny") void meldrite$setJohnny(boolean value);
}
