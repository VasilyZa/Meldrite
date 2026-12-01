package dev.meldrite.v1201.hook;

public interface TntEntityStateAccess extends dev.meldrite.v1201.compat.TntNativeAccess {
    net.minecraft.world.entity.LivingEntity meldrite$getSource();
    void meldrite$setSource(net.minecraft.world.entity.LivingEntity value);
    float meldrite$getYield();
    void meldrite$setYield(float value);
    boolean meldrite$isIncendiary();
    void meldrite$setIncendiary(boolean value);
}
