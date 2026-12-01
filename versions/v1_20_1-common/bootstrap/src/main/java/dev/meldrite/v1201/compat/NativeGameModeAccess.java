package dev.meldrite.v1201.compat;

import net.minecraft.world.level.GameType;

/** Applies the same event decision to live transitions and forced login game modes. */
public interface NativeGameModeAccess {
    boolean meldrite$allowGameMode(GameType requested);
    long meldrite$gameModeRevision();
}
