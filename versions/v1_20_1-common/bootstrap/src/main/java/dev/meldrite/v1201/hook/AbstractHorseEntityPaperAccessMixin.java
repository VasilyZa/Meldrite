package dev.meldrite.v1201.hook;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractHorse.class)
public interface AbstractHorseEntityPaperAccessMixin {
    @Accessor("inventory") SimpleContainer meldrite$getInventory();
    @Invoker("createInventory") void meldrite$resizeInventory();
    @Invoker("getFlag") boolean meldrite$getHorseFlag(int flag);
    @Invoker("setFlag") void meldrite$setHorseFlag(int flag, boolean value);
    @Accessor("mouthCounter") void meldrite$setEatingTicks(int ticks);
}
