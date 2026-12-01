package dev.meldrite.v1201.compat;

/** Cancellation of the native explosion, including a platform start-event veto. */
public interface ExplosionEventAccess {
    boolean meldrite$wasCancelled();
    void meldrite$markCancelled();
}
