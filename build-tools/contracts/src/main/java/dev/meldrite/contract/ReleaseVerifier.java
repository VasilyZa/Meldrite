package dev.meldrite.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Offline release gate for one registered game/loader target and its locked API profile. */
public final class ReleaseVerifier {
    private static final ObjectMapper JSON = new ObjectMapper();
    private ReleaseVerifier() {}

    public static CompatibilityReport verify(Path root) throws Exception {
        return verify(root, TargetSpec.resolve(root, null));
    }

    public static CompatibilityReport verify(Path root, String profile, String distribution) throws Exception {
        TargetSpec target = TargetSpec.forDistribution(root, distribution);
        target.requireProfile(profile);
        return verify(root, target);
    }

    private static CompatibilityReport verify(Path root, TargetSpec target) throws Exception {
        List<String> checks = new ArrayList<>();
        List<String> limitations = new ArrayList<>();
        require(root.resolve("contracts/release-policy.json"), checks, "release-policy");
        Path distributionDirectory = root.resolve(target.distributionDirectory());
        Path requiredCapabilities = distributionDirectory.resolve("required-capabilities.json");
        require(requiredCapabilities, checks, "required-capabilities");
        require(root.resolve("contracts/locks").resolve(target.profile() + ".lock.json"), checks, "paper-lock");
        require(root.resolve("contracts/locks/tools.lock.json"), checks, "tools-lock");
        Path manifest = distributionDirectory.resolve("distribution.json");
        require(manifest, checks, "distribution-manifest");
        Path eula = root.resolve("eula.txt");
        if (Files.isRegularFile(eula)) {
            boolean accepted = Files.readAllLines(eula).stream()
                    .map(line -> line.trim().toLowerCase(Locale.ROOT))
                    .anyMatch("eula=true"::equals);
            if (!accepted) throw new IllegalStateException("EULA_NOT_ACCEPTED");
        }
        checks.add("eula-accepted-and-preserved");
        JsonNode required = JSON.readTree(requiredCapabilities.toFile());
        if (!target.matches(required, "minecraft") || !required.path("capabilities").isArray()) {
            throw new IllegalStateException("INVALID_REQUIRED_CAPABILITIES: " + target.id());
        }
        checks.add("capability-manifest");
        JsonNode distributionDocument = JSON.readTree(manifest.toFile());
        if (!target.matches(distributionDocument, "minecraftVersion")
                || !target.distributionId().equals(distributionDocument.path("id").asText())
                || distributionDocument.path("javaFeature").asInt() != target.javaFeature()) {
            throw new IllegalStateException("INVALID_DISTRIBUTION_MANIFEST: " + target.id());
        }
        checks.add("distribution-manifest-consistent");
        JsonNode policy = JSON.readTree(root.resolve("contracts/release-policy.json").toFile());
        if (policy.path("schemaVersion").asInt() != 2
                || !target.profile().equals(policy.path("targets").path(target.id()).asText())
                || !"preserve-existing-eula".equals(policy.path("eulaPolicy").asText())) {
            throw new IllegalStateException("TARGET_NOT_IN_RELEASE_POLICY: " + target.id());
        }
        checks.add("release-policy-scope");
        limitations.add("client-backed block-break and network transport remain unverified without a client harness");
        return new CompatibilityReport("PASS", checks, limitations);
    }

    private static void require(Path path, List<String> checks, String name) {
        if (!Files.isRegularFile(path)) throw new IllegalStateException("MISSING_RELEASE_ARTIFACT: " + path);
        checks.add(name);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || !args[0].equals("verify")) {
            throw new IllegalArgumentException("Usage: ReleaseVerifier verify <project-root> [--target <target>] [--profile <profile>] [--distribution <distribution>]");
        }
        Path root = Path.of(args[1]).toAbsolutePath().normalize();
        String id = null, profile = null, distribution = null;
        for (int index = 2; index < args.length; index++) {
            if (index + 1 >= args.length) throw new IllegalArgumentException("Missing value for " + args[index]);
            switch (args[index]) {
                case "--target" -> id = args[++index];
                case "--profile" -> profile = args[++index];
                case "--distribution" -> distribution = args[++index];
                default -> throw new IllegalArgumentException("Unknown option: " + args[index]);
            }
        }
        TargetSpec target = id == null && distribution != null
                ? TargetSpec.forDistribution(root, distribution) : TargetSpec.resolve(root, id);
        target.requireProfile(profile);
        if (distribution != null && !target.distributionId().equals(distribution)) {
            throw new IllegalArgumentException("Target " + target.id() + " requires distribution " + target.distributionId());
        }
        CompatibilityReport report = verify(root, target);
        Path output = root.resolve("build/reports/meldrite/verifyRelease").resolve(target.id()).resolve("compatibility-report.json");
        Files.createDirectories(output.getParent());
        var document = target.identify((com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(report.json()));
        String result = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(document);
        Files.writeString(output, result + "\n");
        System.out.println(result);
    }
}
