package dev.meldrite.paper.compat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.ModuleVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.RecordComponentVisitor;
import org.objectweb.asm.TypePath;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/** Classifies actual bytecode and reflection constants before choosing a plugin's access mode. */
public final class InternalAccessDetector {
    private InternalAccessDetector() {}

    // ClassRemapper skips methods/fields/annotations when its delegate returns
    // null. Visit every reference, including nested annotation values and method
    // instructions, but discard output instead of rebuilding each class file.
    // These visitors are stateless and can be shared by independent scans.
    private static final AnnotationVisitor ANNOTATIONS = new AnnotationVisitor(Opcodes.ASM9) {
        @Override public AnnotationVisitor visitAnnotation(String name, String descriptor) { return this; }
        @Override public AnnotationVisitor visitArray(String name) { return this; }
    };
    private static final FieldVisitor FIELDS = new FieldVisitor(Opcodes.ASM9) {
        @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitTypeAnnotation(int reference, TypePath path, String descriptor, boolean visible) { return ANNOTATIONS; }
    };
    private static final RecordComponentVisitor RECORD_COMPONENTS = new RecordComponentVisitor(Opcodes.ASM9) {
        @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitTypeAnnotation(int reference, TypePath path, String descriptor, boolean visible) { return ANNOTATIONS; }
    };
    private static final MethodVisitor METHODS = new MethodVisitor(Opcodes.ASM9) {
        @Override public AnnotationVisitor visitAnnotationDefault() { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitTypeAnnotation(int reference, TypePath path, String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitParameterAnnotation(int parameter, String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitInsnAnnotation(int reference, TypePath path, String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitTryCatchAnnotation(int reference, TypePath path, String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitLocalVariableAnnotation(int reference, TypePath path, org.objectweb.asm.Label[] start, org.objectweb.asm.Label[] end, int[] index, String descriptor, boolean visible) { return ANNOTATIONS; }
    };
    private static final ModuleVisitor MODULE = new ModuleVisitor(Opcodes.ASM9) {};
    private static final ClassVisitor REFERENCES = new ClassVisitor(Opcodes.ASM9) {
        @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public AnnotationVisitor visitTypeAnnotation(int reference, TypePath path, String descriptor, boolean visible) { return ANNOTATIONS; }
        @Override public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) { return FIELDS; }
        @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) { return METHODS; }
        @Override public RecordComponentVisitor visitRecordComponent(String name, String descriptor, String signature) { return RECORD_COMPONENTS; }
        @Override public ModuleVisitor visitModule(String name, int access, String version) { return MODULE; }
    };
    private static final class ReferenceDetector extends Remapper {
        // A class commonly repeats the same API owner in thousands of calls.
        // Deduplicate only within this class; no result survives a JAR scan.
        private final Set<String> inspected = new HashSet<>();
        private boolean found;
        private void inspect(String name) {
            if (!found && inspected.add(name)) found = internal(name);
        }
        @Override public String map(String name) { inspect(name); return name; }
        @Override public Object mapValue(Object value) {
            if (value instanceof String text) inspect(text);
            return super.mapValue(value);
        }
    }

    public static boolean requiresRemapping(Path plugin, List<Path> libraries) throws IOException {
        if (containsInternalAccess(plugin)) return true;
        for (Path library : libraries) if (containsInternalAccess(library)) return true;
        return false;
    }

    public static boolean requiresRemapping(String pluginId, Path plugin, List<Path> libraries) throws IOException {
        boolean internal = requiresRemapping(plugin, libraries);
        if (internal) prepareMappings(pluginId, plugin, libraries);
        return internal;
    }

    public static void prepareMappings(String pluginId, Path plugin, List<Path> libraries) throws IOException {
        LegacyMappings.clearPlugin(pluginId);
        Map<String, List<String>> hierarchy = new HashMap<>();
        var artifacts = new ArrayList<MappingArtifact>();
        for (Path library : libraries) artifacts.add(scan(library, hierarchy));
        MappingArtifact pluginArtifact = scan(plugin, hierarchy);
        for (MappingArtifact artifact : artifacts) index(pluginId, artifact, hierarchy, false);
        index(pluginId, pluginArtifact, hierarchy, true);
    }

    public static void indexLibrary(String ownerId, Path library) throws IOException {
        Map<String, List<String>> hierarchy = new HashMap<>();
        index(ownerId, scan(library, hierarchy), hierarchy, false);
    }

    private record MappingArtifact(Path path, String declaredNamespace, Map<String, NamespaceDetector> detectors,
                                   List<LegacyNameTransform.Declarations> declarations) {}

    private static MappingArtifact scan(Path path, Map<String, List<String>> hierarchy) throws IOException {
        try (JarFile jar = new JarFile(path.toFile())) {
            Map<String, NamespaceDetector> detectors = new HashMap<>();
            var declarations = new ArrayList<LegacyNameTransform.Declarations>();
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().endsWith(".class")) continue;
                try (var input = jar.getInputStream(entry)) {
                    ClassReader reader = new ClassReader(input);
                    var type = new LegacyNameTransform.Declarations(reader);
                    hierarchy.put(type.owner(), type.parents());
                    detectors.put(type.owner(), namespaceDetector(reader, type));
                    declarations.add(type);
                }
            }
            var manifest = jar.getManifest();
            String declared = manifest == null ? null
                    : manifest.getMainAttributes().getValue("paperweight-mappings-namespace");
            return new MappingArtifact(path, declared, detectors, declarations);
        }
    }

    private static void index(String pluginId, MappingArtifact artifact, Map<String, List<String>> hierarchy,
                              boolean plugin) throws IOException {
        Map<String, LegacyMappings.SourceNamespace> sources = new HashMap<>();
        for (var entry : artifact.detectors().entrySet()) {
            LegacyMappings.SourceNamespace source = entry.getValue().sourceNamespace(entry.getKey(), hierarchy);
            if (source != null) sources.put(entry.getKey(), source);
        }
        String declared = artifact.declaredNamespace();
        LegacyMappings.SourceNamespace fallback;
        if (declared == null) {
            fallback = sources.containsValue(LegacyMappings.SourceNamespace.MOJANG)
                    ? LegacyMappings.SourceNamespace.MOJANG : LegacyMappings.SourceNamespace.LEGACY;
        } else if (declared.equalsIgnoreCase("mojang")) {
            fallback = LegacyMappings.SourceNamespace.MOJANG;
        } else if (declared.equalsIgnoreCase("spigot")) {
            fallback = LegacyMappings.SourceNamespace.LEGACY;
        } else {
            throw new IOException("PLUGIN_MAPPING_NAMESPACE_UNSUPPORTED: " + declared + " in " + artifact.path());
        }
        if (plugin) LegacyMappings.registerDefaultNamespace(pluginId, fallback);
        // Preserve physical entry order, including duplicate class names in multi-release JARs.
        for (var type : artifact.declarations()) {
            type.index(pluginId, sources.getOrDefault(type.owner(), fallback));
        }
    }

    static LegacyMappings.SourceNamespace sourceNamespace(ClassReader reader) {
        var parents = new ArrayList<>(List.of(reader.getInterfaces()));
        if (reader.getSuperName() != null) parents.add(reader.getSuperName());
        return namespaceDetector(reader, null).sourceNamespace(reader.getClassName(), Map.of(reader.getClassName(), parents));
    }

    private static NamespaceDetector namespaceDetector(ClassReader reader, LegacyNameTransform.Declarations declarations) {
        var detector = new NamespaceDetector();
        var references = new ClassRemapper(REFERENCES, detector);
        reader.accept(new ClassVisitor(Opcodes.ASM9, references) {
            @Override public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if (declarations != null) declarations.add(false, name, descriptor, access);
                return super.visitField(access, name, descriptor, signature, value);
            }
            @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (declarations != null) declarations.add(true, name, descriptor, access);
                if (!name.startsWith("<") && (access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0) {
                    detector.overrides.add(new NamespaceDetector.Member(true, reader.getClassName(), name, descriptor));
                }
                return super.visitMethod(access, name, descriptor, signature, exceptions);
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return detector;
    }

    private static final class NamespaceDetector extends Remapper {
        private record Member(boolean method, String owner, String name, String descriptor) {}
        private final Set<String> classes = new HashSet<>();
        private final Set<Member> members = new HashSet<>();
        private final List<Member> overrides = new ArrayList<>();
        private boolean legacy;
        private boolean mojang;

        private LegacyMappings.SourceNamespace sourceNamespace(String owner, Map<String, List<String>> hierarchy) {
            var pending = new ArrayDeque<>(hierarchy.getOrDefault(owner, List.of()));
            var visited = new HashSet<String>();
            while (!pending.isEmpty()) {
                String ancestor = pending.removeFirst();
                if (!visited.add(ancestor)) continue;
                if (ancestor.startsWith("net/minecraft/")) {
                    for (Member method : overrides) inspect(new Member(true, ancestor, method.name, method.descriptor));
                }
                pending.addAll(hierarchy.getOrDefault(ancestor, List.of()));
            }
            if (mojang && legacy) throw new IllegalArgumentException("PLUGIN_MAPPING_NAMESPACE_CONFLICT: " + owner);
            if (mojang) return LegacyMappings.SourceNamespace.MOJANG;
            return legacy ? LegacyMappings.SourceNamespace.LEGACY : null;
        }

        @Override public String map(String name) {
            if (name.startsWith("net/minecraft/") && classes.add(name) && LegacyMappings.isLegacyOnlyClass(name)) {
                legacy = true;
            }
            return name;
        }

        @Override public String mapMethodName(String owner, String name, String descriptor) {
            if (owner.startsWith("net/minecraft/") && !name.startsWith("<")) inspect(new Member(true, owner, name, descriptor));
            return name;
        }

        @Override public String mapFieldName(String owner, String name, String descriptor) {
            if (owner.startsWith("net/minecraft/")) inspect(new Member(false, owner, name, descriptor));
            return name;
        }

        private void inspect(Member member) {
            if (!members.add(member)) return;
            boolean legacyMember = LegacyMappings.hasNativeMember(member.method, member.owner, member.name,
                    member.descriptor, LegacyMappings.SourceNamespace.LEGACY);
            boolean mojangMember = LegacyMappings.hasNativeMember(member.method, member.owner, member.name,
                    member.descriptor, LegacyMappings.SourceNamespace.MOJANG);
            if (legacyMember != mojangMember) {
                legacy |= legacyMember;
                mojang |= mojangMember;
            }
        }
    }

    private static boolean containsInternalAccess(Path path) throws IOException {
        try (JarFile jar = new JarFile(path.toFile())) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (!entry.isDirectory() && entry.getName().endsWith(".class")) {
                    var detector = new ReferenceDetector();
                    try (var input = jar.getInputStream(entry)) {
                        new ClassReader(input).accept(new ClassRemapper(
                                REFERENCES, detector), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    }
                    if (detector.found) return true;
                }
            }
        }
        return false;
    }

    private static boolean internal(String name) {
        String dotted = name.replace('/', '.');
        if (dotted.startsWith("[")) dotted = dotted.replaceFirst("^\\[+L?", "");
        return dotted.startsWith("net.minecraft.") || dotted.startsWith("org.bukkit.craftbukkit.")
                || dotted.equals("org.bukkit.craftbukkit") || dotted.equals("net.minecraft")
                || !LegacyNameTransform.reflectionClassName(dotted).equals(dotted);
    }
}
