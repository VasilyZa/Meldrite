package dev.meldrite.v1201.compat;

/** The last native impact decision, retained only by its projectile. */
public interface NativeProjectileImpactAccess {
    NativeProjectileEvents.Impact meldrite$pendingImpact();
    void meldrite$pendingImpact(NativeProjectileEvents.Impact impact);
}
