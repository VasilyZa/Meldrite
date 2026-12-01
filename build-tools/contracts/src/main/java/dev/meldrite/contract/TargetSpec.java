package dev.meldrite.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** The Gradle target registry is also the authority for standalone audits. */
record TargetSpec(String id, String minecraft, String loader, String profile, int javaFeature,
                  String versionDirectory, String sharedNativeDirectory) {
    static TargetSpec resolve(Path root, String id) throws IOException {
        JsonNode registry = ApiInventory.JSON.readTree(root.resolve("gradle/targets.json").toFile());
        String selected = id == null ? registry.path("defaultTarget").asText() : id;
        return read(selected, registry.path("targets").path(selected));
    }

    static TargetSpec forDistribution(Path root, String distribution) throws IOException {
        JsonNode registry = ApiInventory.JSON.readTree(root.resolve("gradle/targets.json").toFile());
        for (Iterator<Map.Entry<String, JsonNode>> it = registry.path("targets").fields(); it.hasNext();) {
            var entry = it.next();
            if (("mc-" + entry.getKey()).equals(distribution)) return read(entry.getKey(), entry.getValue());
        }
        throw new IllegalArgumentException("Unsupported distribution: " + distribution);
    }

    private static TargetSpec read(String id, JsonNode entry) {
        if (!entry.isObject()) throw new IllegalArgumentException("Unsupported target: " + id);
        String minecraft = entry.path("minecraftVersion").asText();
        String loader = entry.path("loader").asText();
        String profile = entry.path("profile").asText();
        String directory = "versions/v" + minecraft.replace('.', '_') + "-" + loader;
        int java = entry.path("javaFeature").asInt();
        String shared = entry.path("sharedNativeDirectory").asText("");
        if (!minecraft.matches("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?") || !loader.matches("[a-z][a-z0-9]*")
                || !id.equals(minecraft + "-" + loader) || !profile.matches("[a-z][a-z0-9]*-[0-9.]+")
                || !directory.equals(entry.path("versionDirectory").asText()) || java < 17
                || (!shared.isEmpty() && !shared.equals("versions/v" + minecraft.replace('.', '_') + "-common"))) {
            throw new IllegalArgumentException("Invalid registered target: " + id);
        }
        return new TargetSpec(id, minecraft, loader, profile, java, directory, shared);
    }

    String distributionId() { return "mc-" + id; }
    String distributionDirectory() { return "distributions/" + distributionId(); }
    String profileDirectory() { return "contracts/profiles/" + profile; }
    String adapterDirectory() { return "adapters/" + profile; }

    String contractDirectory() { return "contracts/targets/" + id; }

    List<String> implementationDirectories() {
        List<String> directories = new ArrayList<>(List.of("modules", adapterDirectory(), versionDirectory, distributionDirectory()));
        if (!sharedNativeDirectory.isEmpty()) directories.add(sharedNativeDirectory);
        return List.copyOf(directories);
    }

    ObjectNode identify(ObjectNode document) {
        return document.put("target", id).put("minecraftVersion", minecraft).put("loader", loader).put("profile", profile);
    }

    void requireProfile(String requested) {
        if (requested != null && !profile.equals(requested)) {
            throw new IllegalArgumentException("Target " + id + " requires profile " + profile + " (requested: " + requested + ")");
        }
    }

    boolean matches(JsonNode document, String minecraftKey) {
        return id.equals(document.path("target").asText()) && minecraft.equals(document.path(minecraftKey).asText())
                && loader.equals(document.path("loader").asText()) && profile.equals(document.path("profile").asText());
    }
}
