package dev.meldrite.v1201.hook;

import net.minecraft.world.LockCode;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BeaconBlockEntity.class)
public interface BeaconBlockEntityAccessMixin {
    @Accessor("levels") int meldrite$level();
    @Accessor("levels") void meldrite$level(int value);
    @Accessor("primaryPower") MobEffect meldrite$primary();
    @Accessor("primaryPower") void meldrite$primary(MobEffect value);
    @Accessor("secondaryPower") MobEffect meldrite$secondary();
    @Accessor("secondaryPower") void meldrite$secondary(MobEffect value);
    @Accessor("lockKey") LockCode meldrite$lock();
    @Accessor("lockKey") void meldrite$lock(LockCode value);
}
