package dev.meldrite.v1201.compat;

/** Internal FULL storage guard, including failed post-load processors retained by LevelChunk. */
public interface NativeLimitedRegionFullChunkAccess {
    void meldrite$bindEntityHandoff(NativeLimitedRegionStorage.Handoff handoff);
    void meldrite$requireEntityHandoffComplete();
}
