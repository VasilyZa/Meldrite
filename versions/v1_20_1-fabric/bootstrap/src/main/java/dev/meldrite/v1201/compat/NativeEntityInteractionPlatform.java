package dev.meldrite.v1201.compat;

/** Fabric has no intervening Forge entity-interaction decision. */
public final class NativeEntityInteractionPlatform {
    private NativeEntityInteractionPlatform() { }

    public static void interact(NativeEntityInteractionEvents.Attempt attempt, Runnable action) {
        if (attempt.dispatch(false)) action.run();
    }
}
