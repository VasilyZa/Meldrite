package dev.meldrite.v1201.hook;

import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.monster.ZombieVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ZombieVillager.class)
public interface ZombieVillagerEntityPaperAccessMixin {
    @Accessor("villagerConversionTime") int meldrite$getConversionTimer();
    @Accessor("villagerConversionTime") void meldrite$setConversionTimer(int ticks);
    @Accessor("conversionStarter") UUID meldrite$getConverter();
    @Accessor("conversionStarter") void meldrite$setConverter(UUID uuid);
    @Accessor("DATA_CONVERTING_ID") static EntityDataAccessor<Boolean> meldrite$converting() { throw new AssertionError(); }
    @Invoker("startConverting") void meldrite$startConversion(UUID uuid, int ticks);
}
