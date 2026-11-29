package dev.meldrite.foundation;

import java.util.Objects;
import java.util.regex.Pattern;

/** Identity of a game/loader pair; availability and API profile are separate from this value. */
public record BuildTarget(String minecraftVersion, String loader) {
    private static final Pattern VERSION = Pattern.compile("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?");
    private static final Pattern LOADER = Pattern.compile("[a-z][a-z0-9]*");

    public BuildTarget {
        if (!VERSION.matcher(Objects.requireNonNull(minecraftVersion)).matches()
                || !LOADER.matcher(Objects.requireNonNull(loader)).matches()) {
            throw new IllegalArgumentException("Invalid target: " + minecraftVersion + "-" + loader);
        }
    }

    public String id() { return minecraftVersion + "-" + loader; }
}
