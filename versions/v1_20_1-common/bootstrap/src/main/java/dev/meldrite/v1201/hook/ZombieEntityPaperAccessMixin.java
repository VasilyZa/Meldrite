package dev.meldrite.v1201.hook;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Zombie.class)
public interface ZombieEntityPaperAccessMixin {
    @Accessor("conversionTime") int meldrite$getWaterConversionTicks();
    @Accessor("conversionTime") void meldrite$setWaterConversionTicks(int ticks);
    @Accessor("inWaterTime") void meldrite$setInWaterTime(int ticks);
    @Accessor("DATA_DROWNED_CONVERSION_ID") static EntityDataAccessor<Boolean> meldrite$convertingInWater() { throw new AssertionError(); }
    @Invoker("startUnderWaterConversion") void meldrite$startWaterConversion(int ticks);
    @Invoker("isSunSensitive") boolean meldrite$burnsInDaylight();
    @Invoker("supportsBreakDoorGoal") boolean meldrite$supportsBreakingDoors();
}
