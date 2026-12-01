package dev.meldrite.v1201.forge.bootstrap;

import dev.meldrite.paper.compat.LegacyMappings;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipInputStream;
import net.minecraftforge.fml.loading.FMLLoader;

/**
 * Converts the shared intermediary plugin tables to Forge 47.4.29's runtime symbols.
 * Forge calls its Mojmap development namespace "mcp" and its production namespace "srg".
 *
 * <p>The build entry point composes Fabric's CC0 intermediary 1.20.1 data, ForgeGradle's
 * official map2obf/map2srg outputs and the shared, server-verified reflection table.
 * The latter supplies inherited declarations omitted from the original intermediary Tiny.
 * Mojang's mapping notice is retained in v1_20_1-common/mappings/README.md.
 */
public final class ForgeRuntimeMappings implements LegacyMappings.RuntimeNamespace {
    private static final String RESOURCE = "/meldrite/mappings/1.20.1-forge/runtime-names.tiny.gz";
    private static final String HEADER = "tiny\t2\t0\tintermediary\tmojang\tsrg";
    private static final String CONTENT_SHA256 =
            "4c29b4dcd4ad0c81fb640a5d40e9ee5501a3d8192c29cb452b9968752679afa4";
    private static final String INTERMEDIARY_SHA256 =
            "26b60a7dac40e19609cdf095f7124a79ea426d8a84344bc8883c7210f0294799";
    // Hash the decompressed FG mappings so normalized gzip metadata is immaterial.
    private static final String TO_OBF_SHA256 =
            "07da3dc8fc17f555fc72e9be5b347373aba5d067a1e0893b9905f1ddc2d55d9e";
    private static final String TO_SRG_SHA256 =
            "621074676b605b4bfae513dada408c7c67468de6a6b4d16906cae21b42d943da";
    private static final String REFLECTION_SHA256 =
            "f25e5069b53ccda6fd8e63ec7515f2b86bdeb761776b4cef539b7237b7abeda6";

    private record Member(boolean method, String owner, String name, String descriptor) {
        private Member {
            Objects.requireNonNull(owner);
            Objects.requireNonNull(name);
            Objects.requireNonNull(descriptor);
        }
    }

    private record MappingData(Map<String, String> classes, Map<Member, String> members) {}
    private record Names(String mojang, String srg) {}

    private final String namespace;
    private final Map<String, String> classes;
    private final Map<String, String> intermediaryClasses;
    private final Map<Member, String> members;
    private final Map<Member, String> intermediaryMembers;

    private ForgeRuntimeMappings(String namespace, MappingData mappings) throws IOException {
        this.namespace = namespace;
        classes = Map.copyOf(mappings.classes);
        intermediaryClasses = Map.copyOf(invert(classes));
        members = Map.copyOf(mappings.members);
        var reverse = new HashMap<Member, String>();
        for (var entry : members.entrySet()) {
            Member source = entry.getKey();
            Member target = new Member(source.method, className(source.owner), entry.getValue(),
                    descriptor(source.descriptor));
            putUnique(reverse, target, source.name);
        }
        intermediaryMembers = Map.copyOf(reverse);
    }

    /** Install before plugin discovery, class transformation or Paper reflection resource export. */
    public static ForgeRuntimeMappings bind() throws IOException {
        ForgeRuntimeMappings mappings = current();
        LegacyMappings.bindRuntime(mappings);
        return mappings;
    }

    /** Shared by early native ABI transforms and the later plugin host binding. */
    public static ForgeRuntimeMappings current() {
        return RuntimeSymbols.MAPPINGS;
    }

    private static final class RuntimeSymbols {
        private static final ForgeRuntimeMappings MAPPINGS = loadCurrent();

        private static ForgeRuntimeMappings loadCurrent() {
            String namespace = FMLLoader.getNaming();
            try {
                return load(namespace);
            } catch (IOException failure) {
                throw new IllegalStateException("MELDRITE_LEGACY_RUNTIME_MAPPINGS_UNAVAILABLE: " + namespace, failure);
            }
        }
    }

    /** Load a verified resource without changing the adapter's active runtime binding. */
    public static ForgeRuntimeMappings load(String namespace) throws IOException {
        int column;
        if ("mcp".equals(namespace)) column = 2;
        else if ("srg".equals(namespace)) column = 3;
        else throw new IOException("FORGE_RUNTIME_NAMESPACE_UNSUPPORTED: " + namespace);
        try (var input = ForgeRuntimeMappings.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IOException("FORGE_RUNTIME_MAPPINGS_MISSING: " + RESOURCE);
            byte[] bytes;
            try (var gzip = new GZIPInputStream(input)) { bytes = gzip.readAllBytes(); }
            verify(bytes, CONTENT_SHA256, RESOURCE);
            return new ForgeRuntimeMappings(namespace, readTiny(bytes, HEADER, column));
        }
    }

    public String namespace() { return namespace; }

    @Override
    public String className(String intermediaryName) {
        Objects.requireNonNull(intermediaryName);
        String result = classes.get(intermediaryName);
        if (result != null) return result;
        if (intermediaryName.startsWith("net/minecraft/class_")
                || intermediaryName.startsWith("net/minecraft/server/class_")) {
            throw new IllegalArgumentException("FORGE_RUNTIME_CLASS_UNMAPPED: " + intermediaryName);
        }
        return intermediaryName;
    }

    @Override
    public String intermediaryClassName(String runtimeName) {
        Objects.requireNonNull(runtimeName);
        return intermediaryClasses.getOrDefault(runtimeName, runtimeName);
    }

    @Override
    public String fieldName(String owner, String name, String descriptor) {
        return memberName(members, new Member(false, owner, name, descriptor), false);
    }

    @Override
    public String methodName(String owner, String name, String descriptor) {
        return memberName(members, new Member(true, owner, name, descriptor), false);
    }

    /** Reverse lookup takes the runtime owner, name and descriptor, including the return type. */
    public String intermediaryFieldName(String owner, String name, String descriptor) {
        return memberName(intermediaryMembers, new Member(false, owner, name, descriptor), true);
    }

    public String intermediaryMethodName(String owner, String name, String descriptor) {
        return memberName(intermediaryMembers, new Member(true, owner, name, descriptor), true);
    }

    /** Convert a JVM field or method descriptor, preserving array rank and primitive types. */
    public String descriptor(String intermediaryDescriptor) {
        return mapDescriptor(intermediaryDescriptor, this::className);
    }

    public String intermediaryDescriptor(String runtimeDescriptor) {
        return mapDescriptor(runtimeDescriptor, this::intermediaryClassName);
    }

    private static String memberName(Map<Member, String> mappings, Member member, boolean reverse) {
        String result = mappings.get(member);
        if (result != null) return result;
        String prefix = reverse ? (member.method ? "m_" : "f_") : (member.method ? "method_" : "field_");
        if (numbered(member.name, prefix) || numbered(member.name, "comp_")) {
            throw new IllegalArgumentException("FORGE_RUNTIME_MEMBER_UNMAPPED: " + member);
        }
        // Constructors, unrenamed library contracts and Forge-added symbols retain their names.
        return member.name;
    }

    private static boolean numbered(String name, String prefix) {
        return name.startsWith(prefix) && name.length() > prefix.length()
                && Character.isDigit(name.charAt(prefix.length()));
    }

    private static String mapDescriptor(String descriptor, UnaryOperator<String> classes) {
        Objects.requireNonNull(descriptor);
        StringBuilder result = new StringBuilder(descriptor.length());
        int position = 0;
        if (descriptor.startsWith("(")) {
            result.append('(');
            position = 1;
            while (position < descriptor.length() && descriptor.charAt(position) != ')') {
                position = appendType(descriptor, position, false, classes, result);
            }
            if (position >= descriptor.length()) throw invalidDescriptor(descriptor);
            result.append(')');
            position = appendType(descriptor, position + 1, true, classes, result);
        } else {
            position = appendType(descriptor, position, false, classes, result);
        }
        if (position != descriptor.length()) throw invalidDescriptor(descriptor);
        return result.toString();
    }

    private static int appendType(String descriptor, int position, boolean allowVoid,
                                  UnaryOperator<String> classes, StringBuilder result) {
        int start = position;
        while (position < descriptor.length() && descriptor.charAt(position) == '[') {
            result.append('[');
            position++;
        }
        if (position >= descriptor.length()) throw invalidDescriptor(descriptor);
        char type = descriptor.charAt(position);
        if (type == 'L') {
            int end = descriptor.indexOf(';', position);
            if (end <= position + 1) throw invalidDescriptor(descriptor);
            String name = descriptor.substring(position + 1, end);
            if (name.indexOf('.') >= 0 || name.indexOf('[') >= 0 || name.indexOf('(') >= 0
                    || name.indexOf(')') >= 0) throw invalidDescriptor(descriptor);
            result.append('L').append(classes.apply(name)).append(';');
            return end + 1;
        }
        if ("ZBCSIJFD".indexOf(type) >= 0 || (type == 'V' && allowVoid && start == position)) {
            result.append(type);
            return position + 1;
        }
        throw invalidDescriptor(descriptor);
    }

    private static IllegalArgumentException invalidDescriptor(String descriptor) {
        return new IllegalArgumentException("FORGE_RUNTIME_DESCRIPTOR_INVALID: " + descriptor);
    }

    /**
     * Reproducible Java 17 build entry point. Arguments are intermediary-v2.jar,
     * map2obf.tsrg.gz, map2srg.tsrg.gz, shared reflection-names.tiny.gz, resource root.
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 5) throw new IllegalArgumentException(
                "Expected intermediary-v2.jar, map2obf.tsrg.gz, map2srg.tsrg.gz, reflection-names.tiny.gz, resource root");
        if (Runtime.version().feature() != 17) {
            throw new IllegalStateException("FORGE_RUNTIME_MAPPINGS_GENERATOR_REQUIRES_JAVA_17");
        }
        MappingData intermediary = readIntermediary(Path.of(args[0]));
        MappingData toObf = readTsrg(readGzip(Path.of(args[1]), TO_OBF_SHA256));
        MappingData toSrg = readTsrg(readGzip(Path.of(args[2]), TO_SRG_SHA256));
        Path reflectionPath = Path.of(args[3]);
        byte[] reflectionBytes = Files.readAllBytes(reflectionPath);
        verify(reflectionBytes, REFLECTION_SHA256, reflectionPath.toString());
        MappingData reflection = readTiny(gunzip(reflectionBytes), "tiny\t2\t0\tintermediary\tmojang", 2);

        Map<String, String> obfToMojang = invert(toObf.classes);
        var classes = new TreeMap<String, Names>();
        var intermediaryToMojang = new HashMap<String, String>();
        for (var entry : intermediary.classes.entrySet()) {
            String mojang = required(obfToMojang, entry.getKey());
            putUnique(classes, entry.getValue(), new Names(mojang, required(toSrg.classes, mojang)));
            putUnique(intermediaryToMojang, entry.getValue(), mojang);
        }

        // TSRG fields omit descriptors. Official obfuscated field names are unique per owner.
        var obfuscatedMembers = new HashMap<Member, Member>();
        for (var entry : toObf.members.entrySet()) {
            Member source = entry.getKey();
            String descriptor = source.method ? mapDescriptor(source.descriptor,
                    name -> toObf.classes.getOrDefault(name, name)) : "";
            Member obfuscated = new Member(source.method, required(toObf.classes, source.owner),
                    entry.getValue(), descriptor);
            putUnique(obfuscatedMembers, obfuscated, source);
        }
        var members = new HashMap<Member, Names>();
        for (var entry : intermediary.members.entrySet()) {
            Member source = entry.getKey();
            Member lookup = new Member(source.method, source.owner, source.name,
                    source.method ? source.descriptor : "");
            Member mojang = required(obfuscatedMembers, lookup);
            Member neutral = new Member(source.method, required(intermediary.classes, source.owner),
                    entry.getValue(), mapDescriptor(source.descriptor,
                    name -> intermediary.classes.getOrDefault(name, name)));
            putUnique(members, neutral, new Names(mojang.name, required(toSrg.members, mojang)));
        }
        for (var entry : reflection.classes.entrySet()) {
            if (!required(classes, entry.getKey()).mojang.equals(entry.getValue())) {
                throw new IOException("FORGE_RUNTIME_REFLECTION_CLASS_CONFLICT: " + entry.getKey());
            }
        }
        for (var entry : reflection.members.entrySet()) {
            Member neutral = entry.getKey();
            if (neutral.name.startsWith("<")) continue;
            Member mojang = new Member(neutral.method, required(intermediaryToMojang, neutral.owner),
                    entry.getValue(), neutral.method ? mapDescriptor(neutral.descriptor,
                    name -> intermediaryToMojang.getOrDefault(name, name)) : "");
            putUnique(members, neutral, new Names(mojang.name, required(toSrg.members, mojang)));
        }

        byte[] bytes = writeTiny(classes, members);
        verify(bytes, CONTENT_SHA256, "generated runtime mappings");
        // Check both inverse indexes before publishing the resource.
        new ForgeRuntimeMappings("mcp", readTiny(bytes, HEADER, 2));
        new ForgeRuntimeMappings("srg", readTiny(bytes, HEADER, 3));
        byte[] compressed;
        try (var output = new ByteArrayOutputStream()) {
            try (var gzip = new GZIPOutputStream(output)) { gzip.write(bytes); }
            compressed = output.toByteArray();
        }
        Path destination = Path.of(args[4]).resolve(RESOURCE.substring(1));
        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), "runtime-names-", ".tmp");
        try {
            Files.write(temporary, compressed);
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temporary); }
        System.out.println("Forge runtime mappings classes=" + classes.size() + " members=" + members.size()
                + " content.sha256=" + sha256(bytes) + " gzip.sha256=" + sha256(compressed));
    }

    private static MappingData readIntermediary(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        verify(bytes, INTERMEDIARY_SHA256, path.toString());
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("mappings/mappings.tiny")) {
                    return readTiny(zip.readAllBytes(), "tiny\t2\t0\tofficial\tintermediary", 2);
                }
            }
        }
        throw new IOException("FORGE_RUNTIME_INTERMEDIARY_ENTRY_MISSING: " + path);
    }

    private static MappingData readTiny(byte[] bytes, String header, int targetColumn) throws IOException {
        var classes = new HashMap<String, String>();
        var members = new HashMap<Member, String>();
        int classColumns = header.split("\t", -1).length - 2;
        try (var reader = new BufferedReader(new StringReader(new String(bytes, StandardCharsets.UTF_8)))) {
            if (!header.equals(reader.readLine())) throw new IOException("FORGE_RUNTIME_TINY_HEADER_INVALID");
            String owner = null;
            for (String line; (line = reader.readLine()) != null;) {
                String[] columns = line.split("\t", -1);
                if (columns.length == classColumns && columns[0].equals("c")) {
                    owner = columns[1];
                    putUnique(classes, owner, columns[targetColumn]);
                } else if (owner != null && columns.length == classColumns + 2 && columns[0].isEmpty()
                        && (columns[1].equals("f") || columns[1].equals("m"))) {
                    Member member = new Member(columns[1].equals("m"), owner, columns[3], columns[2]);
                    putUnique(members, member, columns[targetColumn + 2]);
                } else throw new IOException("FORGE_RUNTIME_TINY_ENTRY_INVALID: " + line);
            }
        }
        return new MappingData(classes, members);
    }

    private static MappingData readTsrg(byte[] bytes) throws IOException {
        var classes = new HashMap<String, String>();
        var members = new HashMap<Member, String>();
        try (var reader = new BufferedReader(new StringReader(new String(bytes, StandardCharsets.UTF_8)))) {
            if (!"tsrg2 left right".equals(reader.readLine())) throw new IOException("FORGE_RUNTIME_TSRG_HEADER_INVALID");
            String owner = null;
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("\t\t")) continue; // Parameters and static metadata.
                String[] columns = line.trim().split("\\s+");
                if (!line.startsWith("\t") && columns.length == 2) {
                    owner = columns[0];
                    putUnique(classes, owner, columns[1]);
                } else if (owner != null && line.startsWith("\t") && columns.length == 2) {
                    putUnique(members, new Member(false, owner, columns[0], ""), columns[1]);
                } else if (owner != null && line.startsWith("\t") && columns.length == 3) {
                    putUnique(members, new Member(true, owner, columns[0], columns[1]), columns[2]);
                } else throw new IOException("FORGE_RUNTIME_TSRG_ENTRY_INVALID: " + line);
            }
        }
        return new MappingData(classes, members);
    }

    private static byte[] writeTiny(Map<String, Names> classes, Map<Member, Names> members) {
        var byOwner = new HashMap<String, List<Member>>();
        for (Member member : members.keySet()) {
            byOwner.computeIfAbsent(member.owner, ignored -> new ArrayList<>()).add(member);
        }
        var order = Comparator.comparing(Member::method).thenComparing(Member::name).thenComparing(Member::descriptor);
        StringBuilder result = new StringBuilder(HEADER).append('\n');
        for (var entry : classes.entrySet()) {
            Names names = entry.getValue();
            result.append("c\t").append(entry.getKey()).append('\t').append(names.mojang).append('\t')
                    .append(names.srg).append('\n');
            List<Member> declarations = byOwner.getOrDefault(entry.getKey(), List.of());
            for (Member member : declarations.stream().sorted(order).toList()) {
                Names targets = members.get(member);
                result.append(member.method ? "\tm\t" : "\tf\t").append(member.descriptor).append('\t')
                        .append(member.name).append('\t').append(targets.mojang).append('\t')
                        .append(targets.srg).append('\n');
            }
        }
        return result.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] readGzip(Path path, String expected) throws IOException {
        byte[] bytes = gunzip(Files.readAllBytes(path));
        verify(bytes, expected, path.toString());
        return bytes;
    }

    private static byte[] gunzip(byte[] bytes) throws IOException {
        try (var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) { return gzip.readAllBytes(); }
    }

    private static <K, V> void putUnique(Map<K, V> map, K key, V value) throws IOException {
        V previous = map.putIfAbsent(key, value);
        if (previous != null && !previous.equals(value)) {
            throw new IOException("FORGE_RUNTIME_MAPPING_CONFLICT: " + key + " = " + previous + " / " + value);
        }
    }

    private static <K, V> V required(Map<K, V> map, K key) throws IOException {
        V value = map.get(key);
        if (value == null) throw new IOException("FORGE_RUNTIME_MAPPING_INPUT_INCOMPLETE: " + key);
        return value;
    }

    private static Map<String, String> invert(Map<String, String> source) throws IOException {
        var reverse = new HashMap<String, String>();
        for (var entry : source.entrySet()) putUnique(reverse, entry.getValue(), entry.getKey());
        return reverse;
    }

    private static void verify(byte[] bytes, String expected, String source) throws IOException {
        String actual = sha256(bytes);
        if (!expected.equals(actual)) {
            throw new IOException("FORGE_RUNTIME_MAPPINGS_CHECKSUM_MISMATCH: " + source + " expected="
                    + expected + " actual=" + actual);
        }
    }

    private static String sha256(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException failure) { throw new IllegalStateException("SHA-256 unavailable", failure); }
    }
}
