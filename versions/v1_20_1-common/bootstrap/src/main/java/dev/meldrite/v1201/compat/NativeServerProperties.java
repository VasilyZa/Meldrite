package dev.meldrite.v1201.compat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Properties;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.dedicated.DedicatedServerProperties;

/** Re-read the native settings without writing the previous generation back to disk. */
public final class NativeServerProperties {
    private NativeServerProperties() { }

    public static void reload(DedicatedServer server) {
        var loader = server.settings;
        var source = new Properties();
        try {
            try (var reader = Files.newBufferedReader(loader.source, StandardCharsets.UTF_8)) {
                source.load(reader);
            } catch (CharacterCodingException legacyEncoding) {
                source.clear();
                try (var reader = Files.newBufferedReader(loader.source, StandardCharsets.ISO_8859_1)) {
                    source.load(reader);
                }
            }
        } catch (IOException failure) {
            throw new UncheckedIOException("Failed to reload server properties: " + loader.source, failure);
        }
        // The native handler parses defaults and validates the property types.
        var properties = new DedicatedServerProperties(source);
        loader.properties = properties;
        server.setMotd(properties.motd);
        server.setPvpAllowed(properties.pvp);
        server.setFlightAllowed(properties.allowFlight);
        server.setEnforceWhitelist(properties.enforceWhitelist);
        var players = server.getPlayerList();
        players.maxPlayers = properties.maxPlayers;
        // The dedicated setter persists the file; reload already read that file.
        players.doWhiteList = properties.whiteList.get();
        players.setViewDistance(properties.viewDistance);
        players.setSimulationDistance(properties.simulationDistance);
    }
}
