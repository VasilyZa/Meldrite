package dev.meldrite.v1201.compat;

import java.nio.file.Path;

/** Restricts the root-directory override to a separately locked world store. */
public interface WorldStorageAccess {
    void meldrite$worldRoot(Path root);
}
