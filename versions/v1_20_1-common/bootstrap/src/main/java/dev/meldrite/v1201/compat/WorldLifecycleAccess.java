package dev.meldrite.v1201.compat;

/** Per-level ownership of an independently opened Bukkit world. */
public interface WorldLifecycleAccess {
    NativeWorldData meldrite$worldData();
    void meldrite$worldData(NativeWorldData data);
    boolean meldrite$worldTicking();
    void meldrite$beginWorldTick();
    void meldrite$endWorldTick();
    boolean meldrite$worldClosed();
    boolean meldrite$worldSaving();
    boolean meldrite$worldUnloading();
    void meldrite$worldUnloading(boolean unloading);
}
