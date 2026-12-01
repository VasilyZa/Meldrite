package dev.meldrite.v1201.compat;

/** Persisted population state follows a chunk from generation into the live world. */
public interface NativeChunkPopulationAccess {
    int meldrite$getLegacyPopulationState();
    void meldrite$setLegacyPopulationState(int state);
}
