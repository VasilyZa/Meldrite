package dev.meldrite.v1201.hook;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Creeper.class)
public interface CreeperEntityPaperAccessMixin {
    @Accessor("DATA_IS_POWERED") static EntityDataAccessor<Boolean> meldrite$charged() { throw new AssertionError(); }
    @Accessor("DATA_IS_IGNITED") static EntityDataAccessor<Boolean> meldrite$ignited() { throw new AssertionError(); }
    @Accessor("swell") int meldrite$getCurrentFuseTime();
    @Accessor("swell") void meldrite$setCurrentFuseTime(int value);
    @Accessor("maxSwell") int meldrite$getFuseTime();
    @Accessor("maxSwell") void meldrite$setFuseTime(int value);
    @Accessor("explosionRadius") int meldrite$getExplosionRadius();
    @Accessor("explosionRadius") void meldrite$setExplosionRadius(int value);
    @Invoker("explodeCreeper") void meldrite$explode();
}
