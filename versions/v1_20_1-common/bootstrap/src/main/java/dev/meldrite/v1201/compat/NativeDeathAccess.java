package dev.meldrite.v1201.compat;

/** Native death bookkeeping needed when a non-player death event revives its entity. */
public interface NativeDeathAccess {
    boolean meldrite$isDeathStarted();

    void meldrite$setDeathStarted(boolean value);
}
