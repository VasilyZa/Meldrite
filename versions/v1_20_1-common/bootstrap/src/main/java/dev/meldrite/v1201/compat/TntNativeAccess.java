package dev.meldrite.v1201.compat;
public interface TntNativeAccess {
    net.minecraft.world.entity.LivingEntity meldrite$getSource();
    void meldrite$setSource(net.minecraft.world.entity.LivingEntity value);
    float meldrite$getYield();
    void meldrite$setYield(float value);
    boolean meldrite$isIncendiary();
    void meldrite$setIncendiary(boolean value);
    float meldrite$resolveYield(float nativeYield);
    boolean meldrite$resolveIncendiary(boolean nativeValue);
}
