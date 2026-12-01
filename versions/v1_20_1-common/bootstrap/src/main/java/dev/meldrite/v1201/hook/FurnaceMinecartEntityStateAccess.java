package dev.meldrite.v1201.hook;

public interface FurnaceMinecartEntityStateAccess extends dev.meldrite.v1201.compat.FurnaceMinecartNativeAccess {
    int meldrite$getFuel();
    void meldrite$setFuel(int value);
}
