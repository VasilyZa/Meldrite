package dev.meldrite.v1201.console;

import net.minecraft.commands.CommandSource;

/** The original output owner, which is retained when execute changes the acting entity. */
public interface NativeCommandOutput {
    CommandSource meldrite$commandOutput();
}
