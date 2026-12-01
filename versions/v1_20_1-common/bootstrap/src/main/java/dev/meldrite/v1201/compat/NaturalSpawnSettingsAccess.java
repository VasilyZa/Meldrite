package dev.meldrite.v1201.compat;

/** Binds one world's spawn settings to its native global and local population counters. */
public interface NaturalSpawnSettingsAccess {
    void meldrite$spawnRules(NativeWorldSettings.SpawnRules rules);
}
