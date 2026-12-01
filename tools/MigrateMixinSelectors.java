import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Repairs annotation symbols in an existing Mercury migration using original sources.
 * Run with a JDK source launcher, without compiling the project.
 *
 * java tools/MigrateMixinSelectors.java --source <original-hook-directory>
 *     --staging <migrated-hook-directory> --yarn-mappings <tiny-v2>
 *     --mojmap-mappings <tiny-v2> --yarn-jar <named-jar>
 *     --mojmap-jar <named-jar> [--apply]
 * Supply third-party selector owners, such as Brigadier, on the launcher's classpath.
 *
 * Emits JSON Lines with input hashes, changes, unresolved symbols and a summary.
 * Exit 0 means the symbol audit is clean, 2 means edits are pending, and 3 means
 * unresolved symbols require review. Only --apply writes migrated Java files.
 */
class MigrateMixinSelectors {
    static final Set<String> INJECTORS = Set.of("Inject", "Redirect", "ModifyArg", "ModifyArgs",
            "ModifyVariable", "ModifyConstant", "WrapOperation", "WrapMethod", "WrapWithCondition",
            "ModifyExpressionValue", "ModifyReturnValue", "ModifyReceiver");
    static final Pattern DESCRIPTOR_CLASS = Pattern.compile("L([^;]+);");
    final Tiny yarn;
    final Tiny mojmap;
    final JarIndex yarnJar;
    final JarIndex mojmapJar;
    final Map<String, String> classes = new HashMap<>();
    final Map<Symbol, String> members = new HashMap<>();
    final Map<String, Integer> counts = new TreeMap<>();
    int unresolved;
    int changed;

    record Symbol(String owner, String kind, String name, String descriptor) {}
    record Member(String kind, String descriptor, List<String> names) {}
    record TypeMapping(List<String> names, List<Member> members) {}
    record NativeClass(List<String> parents, List<Symbol> members) {}
    record Resolution(String name, String descriptor, List<Symbol> declarations) {}
    record Annotation(AnnotationTree tree, Tree declaration) {}
    record Edit(int start, int end, String replacement) {}

    static final class Tiny {
        final List<String> namespaces;
        final List<TypeMapping> types = new ArrayList<>();
        final Map<String, TypeMapping> byNamed = new HashMap<>();
        final Map<String, String> baseToNamed = new HashMap<>();
        final Map<String, String> baseToIntermediary = new HashMap<>();

        Tiny(Path path) throws IOException {
            List<String> lines = Files.readAllLines(path);
            String[] header = lines.get(0).split("\t");
            if (!header[0].equals("tiny") || !header[1].equals("2")) {
                throw new IllegalArgumentException("Expected Tiny v2: " + path);
            }
            namespaces = Arrays.asList(header).subList(3, header.length);
            int named = namespaces.indexOf("named");
            int intermediary = namespaces.indexOf("intermediary");
            if (named < 0 || intermediary < 0) {
                throw new IllegalArgumentException("Missing named/intermediary namespace: " + path);
            }
            TypeMapping current = null;
            for (String line : lines.subList(1, lines.size())) {
                String[] parts = line.split("\t", -1);
                if (parts[0].equals("c")) {
                    current = new TypeMapping(Arrays.asList(parts).subList(1, parts.length), new ArrayList<>());
                    types.add(current);
                    byNamed.put(current.names.get(named), current);
                    baseToNamed.put(current.names.get(0), current.names.get(named));
                    baseToIntermediary.put(current.names.get(0), current.names.get(intermediary));
                } else if (parts.length >= 4 && parts[0].isEmpty()
                        && (parts[1].equals("m") || parts[1].equals("f"))) {
                    Objects.requireNonNull(current).members.add(new Member(parts[1], parts[2],
                            Arrays.asList(parts).subList(3, parts.length)));
                }
            }
        }

        String name(TypeMapping type, String namespace) {
            return type.names.get(namespaces.indexOf(namespace));
        }

        String name(Member member, String namespace) {
            return member.names.get(namespaces.indexOf(namespace));
        }

        Map<Symbol, String> stableMembers() {
            Map<Symbol, String> result = new HashMap<>();
            for (TypeMapping type : types) {
                for (Member member : type.members) {
                    result.put(new Symbol(name(type, "intermediary"), member.kind,
                            name(member, "intermediary"), descriptor(member.descriptor, baseToIntermediary)),
                            name(member, "named"));
                }
            }
            return result;
        }
    }

    /** Reads JVM declarations and inheritance directly, without loading game classes. */
    static final class JarIndex implements AutoCloseable {
        final ZipFile zip;
        final Map<String, NativeClass> cache = new HashMap<>();

        JarIndex(Path path) throws IOException {
            zip = new ZipFile(path.toFile());
        }

        boolean contains(String owner) {
            return zip.getEntry(owner + ".class") != null;
        }

        NativeClass type(String owner) throws IOException {
            if (cache.containsKey(owner)) return cache.get(owner);
            var entry = zip.getEntry(owner + ".class");
            InputStream stream = entry == null ? ClassLoader.getSystemResourceAsStream(owner + ".class")
                    : zip.getInputStream(entry);
            if (stream == null) return new NativeClass(List.of(), List.of());
            try (var in = new DataInputStream(stream)) {
                if (in.readInt() != 0xCAFEBABE) throw new IOException("Invalid class " + owner);
                in.readUnsignedShort();
                in.readUnsignedShort();
                Object[] pool = new Object[in.readUnsignedShort()];
                for (int index = 1; index < pool.length; index++) {
                    int tag = in.readUnsignedByte();
                    switch (tag) {
                        case 1 -> pool[index] = in.readUTF();
                        case 7 -> pool[index] = in.readUnsignedShort();
                        case 3, 4, 9, 10, 11, 12, 17, 18 -> in.skipNBytes(4);
                        case 5, 6 -> { in.skipNBytes(8); index++; }
                        case 8, 16, 19, 20 -> in.skipNBytes(2);
                        case 15 -> in.skipNBytes(3);
                        default -> throw new IOException("Unknown constant tag " + tag + " in " + owner);
                    }
                }
                in.readUnsignedShort();
                in.readUnsignedShort();
                List<String> parents = new ArrayList<>();
                int parent = in.readUnsignedShort();
                if (parent != 0) parents.add((String) pool[(int) pool[parent]]);
                int interfaces = in.readUnsignedShort();
                for (int index = 0; index < interfaces; index++) {
                    parents.add((String) pool[(int) pool[in.readUnsignedShort()]]);
                }
                List<Symbol> declarations = new ArrayList<>();
                for (String kind : List.of("f", "m")) {
                    int size = in.readUnsignedShort();
                    for (int index = 0; index < size; index++) {
                        in.readUnsignedShort();
                        String name = (String) pool[in.readUnsignedShort()];
                        String desc = (String) pool[in.readUnsignedShort()];
                        declarations.add(new Symbol(owner, kind, name, desc));
                        skipAttributes(in);
                    }
                }
                var result = new NativeClass(parents, declarations);
                cache.put(owner, result);
                return result;
            }
        }

        static void skipAttributes(DataInputStream in) throws IOException {
            int count = in.readUnsignedShort();
            for (int index = 0; index < count; index++) {
                in.readUnsignedShort();
                in.skipNBytes(Integer.toUnsignedLong(in.readInt()));
            }
        }

        List<Symbol> lookup(String owner, String kind, String name, String desc) throws IOException {
            Map<String, Symbol> found = new LinkedHashMap<>();
            lookup(owner, kind, name, desc, new HashSet<>(), found);
            return new ArrayList<>(found.values());
        }

        void lookup(String owner, String kind, String name, String desc, Set<String> seen,
                Map<String, Symbol> found) throws IOException {
            if (!seen.add(owner)) return;
            NativeClass type = type(owner);
            for (Symbol member : type.members) {
                if (member.kind.equals(kind) && member.name.equals(name)
                        && (desc == null || member.descriptor.equals(desc))) {
                    found.putIfAbsent(member.descriptor, member);
                }
            }
            if (name.equals("<init>") || name.equals("<clinit>")) return;
            for (String parent : type.parents) lookup(parent, kind, name, desc, seen, found);
        }

        @Override public void close() throws IOException { zip.close(); }
    }

    static final class Unit {
        final Path path;
        final String text;
        final CompilationUnitTree tree;
        final SourcePositions positions;
        final List<Annotation> annotations = new ArrayList<>();
        final Map<String, String> imports = new HashMap<>();
        final List<String> wildcardImports = new ArrayList<>();
        final Set<String> known;

        Unit(Path path, Set<String> known) throws IOException {
            this.path = path;
            this.text = Files.readString(path);
            this.known = known;
            var diagnostics = new DiagnosticCollector<JavaFileObject>();
            var compiler = ToolProvider.getSystemJavaCompiler();
            try (var manager = compiler.getStandardFileManager(diagnostics, null, null)) {
                var task = (JavacTask) compiler.getTask(null, manager, diagnostics, List.of("-proc:none"),
                        null, manager.getJavaFileObjects(path));
                tree = task.parse().iterator().next();
                positions = Trees.instance(task).getSourcePositions();
                for (var diagnostic : diagnostics.getDiagnostics()) {
                    if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                        throw new IOException("Parse failure: " + diagnostic);
                    }
                }
            }
            for (ImportTree imported : tree.getImports()) {
                if (!imported.isStatic()) {
                    String name = imported.getQualifiedIdentifier().toString();
                    if (name.endsWith(".*")) wildcardImports.add(name.substring(0, name.length() - 2));
                    else imports.put(name.substring(name.lastIndexOf('.') + 1), name);
                }
            }
            new TreePathScanner<Void, Void>() {
                @Override public Void visitAnnotation(AnnotationTree annotation, Void ignored) {
                    var parent = getCurrentPath().getParentPath();
                    while (parent != null && !(parent.getLeaf() instanceof MethodTree)
                            && !(parent.getLeaf() instanceof VariableTree)
                            && !(parent.getLeaf() instanceof ClassTree)) {
                        parent = parent.getParentPath();
                    }
                    annotations.add(new Annotation(annotation, Objects.requireNonNull(parent).getLeaf()));
                    return super.visitAnnotation(annotation, ignored);
                }
            }.scan(tree, null);
        }

        String internal(String javaName) {
            String first = javaName.split("\\.", 2)[0];
            String qualified = javaName;
            if (imports.containsKey(first)) qualified = imports.get(first) + javaName.substring(first.length());
            String candidate = qualified.replace('.', '/');
            if (known.contains(candidate)) return candidate;
            if (!imports.containsKey(first)) {
                Set<String> candidates = new TreeSet<>();
                for (String imported : wildcardImports) {
                    String wildcard = imported.replace('.', '/') + "/" + javaName.replace('.', '$');
                    if (known.contains(wildcard)) candidates.add(wildcard);
                }
                if (candidates.size() > 1) throw new IllegalArgumentException("Ambiguous wildcard type " + javaName + ": " + candidates);
                if (candidates.size() == 1) return candidates.iterator().next();
            }
            for (int index = qualified.lastIndexOf('.'); index > 0; index = qualified.lastIndexOf('.', index - 1)) {
                candidate = qualified.substring(0, index).replace('.', '/') + "$"
                        + qualified.substring(index + 1).replace('.', '$');
                if (known.contains(candidate)) return candidate;
            }
            if (!qualified.contains(".")) {
                try { return Class.forName("java.lang." + qualified).getName().replace('.', '/'); }
                catch (ClassNotFoundException ignored) { return tree.getPackageName().toString().replace('.', '/') + "/" + qualified; }
            }
            // For non-game types the first upper-case component starts the binary class name.
            String[] parts = qualified.split("\\.");
            StringBuilder result = new StringBuilder(parts[0]);
            boolean nested = Character.isUpperCase(parts[0].charAt(0));
            for (int index = 1; index < parts.length; index++) {
                result.append(nested ? '$' : '/').append(parts[index]);
                nested |= Character.isUpperCase(parts[index].charAt(0));
            }
            return result.toString();
        }

        String type(Tree type) {
            if (type instanceof ParameterizedTypeTree parameterized) return type(parameterized.getType());
            if (type instanceof AnnotatedTypeTree annotated) return type(annotated.getUnderlyingType());
            if (type instanceof ArrayTypeTree array) return "[" + type(array.getType());
            return switch (type.toString()) {
                case "void" -> "V";
                case "boolean" -> "Z";
                case "byte" -> "B";
                case "char" -> "C";
                case "short" -> "S";
                case "int" -> "I";
                case "long" -> "J";
                case "float" -> "F";
                case "double" -> "D";
                default -> "L" + internal(type.toString()) + ";";
            };
        }

        String methodDescriptor(MethodTree method) {
            StringBuilder descriptor = new StringBuilder("(");
            for (VariableTree parameter : method.getParameters()) descriptor.append(type(parameter.getType()));
            return descriptor.append(')').append(type(method.getReturnType())).toString();
        }

        List<String> targets() {
            List<String> result = new ArrayList<>();
            for (Annotation annotation : annotations) {
                if (!simple(annotation.tree).equals("Mixin")) continue;
                for (ExpressionTree expression : elements(attribute(annotation.tree, "value"))) {
                    if (!(expression instanceof MemberSelectTree select)
                            || !select.getIdentifier().contentEquals("class")) {
                        throw new IllegalArgumentException("Unsupported Mixin target: " + expression);
                    }
                    result.add(internal(select.getExpression().toString()));
                }
                for (ExpressionTree expression : elements(attribute(annotation.tree, "targets"))) {
                    result.add(string(expression).replace('.', '/'));
                }
            }
            return result;
        }

        long line(Tree node) { return tree.getLineMap().getLineNumber(positions.getStartPosition(tree, node)); }
    }

    MigrateMixinSelectors(Map<String, Path> args) throws IOException {
        yarn = new Tiny(args.get("yarn-mappings"));
        mojmap = new Tiny(args.get("mojmap-mappings"));
        yarnJar = new JarIndex(args.get("yarn-jar"));
        mojmapJar = new JarIndex(args.get("mojmap-jar"));
        Map<String, String> targetClasses = new HashMap<>();
        for (TypeMapping type : mojmap.types) targetClasses.put(mojmap.name(type, "intermediary"), mojmap.name(type, "named"));
        Map<Symbol, String> targetMembers = mojmap.stableMembers();
        for (TypeMapping type : yarn.types) {
            String owner = yarn.name(type, "named");
            String stableOwner = yarn.name(type, "intermediary");
            String target = targetClasses.get(stableOwner);
            if (target == null) {
                target = yarn.name(type, "official");
                if (!mojmapJar.contains(target)) {
                    throw new IllegalArgumentException("Missing Mojmap class " + stableOwner);
                }
            }
            classes.put(owner, target);
            for (Member member : type.members) {
                Symbol stable = new Symbol(stableOwner, member.kind, yarn.name(member, "intermediary"),
                        descriptor(member.descriptor, yarn.baseToIntermediary));
                String name = targetMembers.getOrDefault(stable, yarn.name(member, "official"));
                members.put(new Symbol(owner, member.kind, yarn.name(member, "named"),
                        descriptor(member.descriptor, yarn.baseToNamed)), name);
            }
        }
    }

    static String descriptor(String descriptor, Map<String, String> mapping) {
        return DESCRIPTOR_CLASS.matcher(descriptor).replaceAll(match ->
                java.util.regex.Matcher.quoteReplacement("L" + mapping.getOrDefault(match.group(1), match.group(1)) + ";"));
    }

    String mappedName(Symbol symbol, Set<String> seen) throws IOException {
        String direct = members.get(symbol);
        if (direct != null) return direct;
        if (!seen.add(symbol.owner)) return symbol.name;
        Set<String> inherited = new HashSet<>();
        for (String parent : yarnJar.type(symbol.owner).parents) {
            if (!yarnJar.lookup(parent, symbol.kind, symbol.name, symbol.descriptor).isEmpty()) {
                inherited.add(mappedName(new Symbol(parent, symbol.kind, symbol.name, symbol.descriptor), seen));
            }
        }
        if (inherited.size() > 1) throw new IllegalArgumentException("Conflicting inherited names for " + symbol + ": " + inherited);
        return inherited.isEmpty() ? symbol.name : inherited.iterator().next();
    }

    Resolution resolve(String owner, String kind, String name, String desc) throws IOException {
        return resolve(owner, kind, name, desc, false);
    }

    Resolution resolve(String owner, String kind, String name, String desc, boolean declaredOnly) throws IOException {
        List<Symbol> declarations = declaredOnly ? yarnJar.type(owner).members.stream()
                .filter(member -> member.kind.equals(kind) && member.name.equals(name)
                        && (desc == null || member.descriptor.equals(desc))).toList()
                : yarnJar.lookup(owner, kind, name, desc);
        if (declarations.isEmpty()) {
            throw new IllegalArgumentException("No Yarn declaration " + new Symbol(owner, kind, name, desc));
        }
        Set<String> names = new TreeSet<>();
        for (Symbol declaration : declarations) {
            String mapped = mappedName(declaration, new HashSet<>());
            String expectedDescriptor = descriptor(declaration.descriptor, classes);
            String expectedOwner = classes.getOrDefault(owner, owner);
            if (mojmapJar.lookup(expectedOwner, kind, mapped, expectedDescriptor).isEmpty()) {
                throw new IllegalArgumentException("Missing Mojmap declaration "
                        + new Symbol(expectedOwner, kind, mapped, expectedDescriptor) + " from " + declaration);
            }
            names.add(mapped);
        }
        if (names.size() != 1) throw new IllegalArgumentException("Ambiguous overloaded selector " + owner + ";" + name
                + " -> " + names + " declarations=" + declarations);
        return new Resolution(names.iterator().next(), desc == null ? null : descriptor(desc, classes), declarations);
    }

    String selector(String selector, List<String> targets, String defaultKind, boolean declaredOnly) throws IOException {
        String owner = null;
        String remaining = selector;
        if (remaining.startsWith("L") && remaining.contains(";")) {
            int end = remaining.indexOf(';');
            owner = remaining.substring(1, end);
            remaining = remaining.substring(end + 1);
        }
        int delimiter = remaining.indexOf('(');
        String kind = "m";
        if (delimiter < 0) { delimiter = remaining.indexOf(':'); kind = defaultKind; }
        String name = delimiter < 0 ? remaining : remaining.substring(0, delimiter);
        String desc = delimiter < 0 ? null : remaining.substring(delimiter + (kind.equals("f") ? 1 : 0));
        if (name.contains("*") || name.contains("{") || name.isEmpty()) {
            throw new IllegalArgumentException("Unsupported selector syntax " + selector);
        }
        Set<String> mappedNames = new TreeSet<>();
        List<String> owners = owner == null ? targets : List.of(owner);
        if (owners.isEmpty()) throw new IllegalArgumentException("Missing owner for " + selector);
        for (String target : owners) mappedNames.add(resolve(target, kind, name, desc, declaredOnly).name);
        if (mappedNames.size() != 1) throw new IllegalArgumentException("Conflicting Mixin targets for " + selector + ": " + mappedNames);
        return (owner == null ? "" : "L" + classes.getOrDefault(owner, owner) + ";")
                + mappedNames.iterator().next() + (desc == null ? "" : (kind.equals("f") ? ":" : "") + descriptor(desc, classes));
    }

    void count(String key) { counts.merge(key, 1, Integer::sum); }

    void problem(Unit source, Annotation annotation, String selector, Exception failure) {
        unresolved++;
        emit(Map.of("event", "unresolved", "file", source.path.getFileName().toString(),
                "line", source.line(annotation.tree), "annotation", simple(annotation.tree),
                "selector", selector, "targets", source.targets(), "reason", failure.toString()));
    }

    void edit(Unit staging, Annotation annotation, ExpressionTree expression, String expected,
            String original, List<Edit> edits) {
        String current = string(expression);
        if (current.equals(expected)) return;
        edits.add(new Edit((int) staging.positions.getStartPosition(staging.tree, expression),
                (int) staging.positions.getEndPosition(staging.tree, expression), quote(expected)));
        changed++;
        emit(Map.of("event", "change", "file", staging.path.getFileName().toString(),
                "line", staging.line(expression), "annotation", simple(annotation.tree),
                "source", original, "current", current, "expected", expected));
    }

    void strings(Unit source, Unit staging, Annotation from, Annotation to, String attribute,
            List<String> targets, List<Edit> edits, String kind) {
        List<ExpressionTree> originals = elements(attribute(from.tree, attribute));
        List<ExpressionTree> migrated = elements(attribute(to.tree, attribute));
        if (originals.size() != migrated.size()) throw new IllegalArgumentException("Annotation attribute shape changed " + from.tree);
        for (int index = 0; index < originals.size(); index++) {
            String original = string(originals.get(index));
            count(simple(from.tree) + "." + attribute);
            try {
                String expected;
                if (simple(from.tree).equals("Mixin")) {
                    String owner = original.replace('.', '/');
                    if (!yarnJar.contains(owner)) throw new IllegalArgumentException("Missing Yarn target " + owner);
                    expected = classes.getOrDefault(owner, owner).replace('/', '.');
                    if (!mojmapJar.contains(expected.replace('.', '/'))) throw new IllegalArgumentException("Missing Mojmap target " + expected);
                } else {
                    expected = selector(original, targets, kind, INJECTORS.contains(simple(from.tree)));
                    // Mercury can narrow an overloaded bare name to an exact descriptor.
                    String current = string(migrated.get(index));
                    if (original.indexOf('(') < 0 && !current.equals(expected)
                            && current.startsWith(expected + "(")) {
                        int start = current.indexOf('(');
                        for (String owner : targets) {
                            Resolution resolved = resolve(owner, kind, original, null, true);
                            if (resolved.declarations.stream().noneMatch(member ->
                                    descriptor(member.descriptor, classes).equals(current.substring(start)))) {
                                throw new IllegalArgumentException("Invalid narrowed selector " + current);
                            }
                        }
                        expected = current;
                    }
                }
                edit(staging, to, migrated.get(index), expected, original, edits);
            } catch (IllegalArgumentException | IOException failure) {
                problem(source, from, original, failure);
            }
        }
    }

    void accessor(Unit source, Unit staging, Annotation from, Annotation to, List<String> targets,
            List<Edit> edits) {
        String kind = simple(from.tree).equals("Accessor") ? "f" : "m";
        ExpressionTree value = attribute(from.tree, "value");
        if (value == null) throw new IllegalArgumentException("Implicit accessor requires explicit review " + from.tree);
        String original = string(value);
        count(simple(from.tree));
        try {
            MethodTree method = (MethodTree) from.declaration;
            String desc;
            if (kind.equals("f")) {
                desc = source.type(method.getReturnType());
                if (desc.equals("V") && method.getParameters().size() == 1) {
                    desc = source.type(method.getParameters().get(0).getType());
                } else if (!method.getParameters().isEmpty()) {
                    throw new IllegalArgumentException("Invalid accessor signature " + method);
                }
            } else {
                desc = source.methodDescriptor(method);
                if (original.equals("<init>")) desc = desc.substring(0, desc.indexOf(')') + 1) + "V";
            }
            Set<String> names = new TreeSet<>();
            for (String owner : targets) names.add(resolve(owner, kind, original, desc).name);
            if (names.size() != 1) throw new IllegalArgumentException("Accessor target mismatch " + names);
            edit(staging, to, attribute(to.tree, "value"), names.iterator().next(), original, edits);
            MethodTree migrated = (MethodTree) to.declaration;
            String actualDescriptor = staging.methodDescriptor(migrated);
            String expectedDescriptor = descriptor(source.methodDescriptor(method), classes);
            if (!actualDescriptor.equals(expectedDescriptor)) {
                throw new IllegalArgumentException("Accessor method descriptor mismatch " + actualDescriptor + " expected " + expectedDescriptor);
            }
        } catch (IllegalArgumentException | IOException failure) {
            problem(source, from, original, failure);
        }
    }

    void shadow(Unit source, Unit staging, Annotation from, Annotation to, List<String> targets) {
        count("Shadow");
        String name;
        String desc;
        String actualName;
        String actualDesc;
        String kind;
        if (from.declaration instanceof VariableTree field) {
            kind = "f";
            name = field.getName().toString();
            desc = source.type(field.getType());
            var migrated = (VariableTree) to.declaration;
            actualName = migrated.getName().toString();
            actualDesc = staging.type(migrated.getType());
        } else {
            kind = "m";
            var method = (MethodTree) from.declaration;
            name = method.getName().toString();
            desc = source.methodDescriptor(method);
            var migrated = (MethodTree) to.declaration;
            actualName = migrated.getName().toString();
            actualDesc = staging.methodDescriptor(migrated);
        }
        try {
            for (String owner : targets) {
                Resolution expected = resolve(owner, kind, name, desc);
                if (!actualName.equals(expected.name) || !actualDesc.equals(expected.descriptor)) {
                    throw new IllegalArgumentException("Shadow mismatch actual=" + actualName + actualDesc
                            + " expected=" + expected.name + expected.descriptor + " declarations=" + expected.declarations);
                }
            }
        } catch (IllegalArgumentException | IOException failure) {
            problem(source, from, name + desc, failure);
        }
    }

    boolean disabled(AnnotationTree annotation) {
        ExpressionTree expression = attribute(annotation, "remap");
        return expression != null && expression.toString().equals("false");
    }

    void file(Path original, Path migrated, boolean apply) throws IOException {
        Unit source = new Unit(original, classes.keySet());
        Unit staging = new Unit(migrated, new HashSet<>(classes.values()));
        if (source.annotations.size() != staging.annotations.size()) {
            throw new IllegalArgumentException("Annotation count changed " + original);
        }
        List<String> targets = source.targets();
        if (targets.isEmpty()) return;
        count("MixinFiles");
        boolean disabled = source.annotations.stream().anyMatch(annotation ->
                simple(annotation.tree).equals("Mixin") && disabled(annotation.tree));
        List<Edit> edits = new ArrayList<>();
        for (int index = 0; index < source.annotations.size(); index++) {
            Annotation from = source.annotations.get(index);
            Annotation to = staging.annotations.get(index);
            String annotation = simple(from.tree);
            if (!annotation.equals(simple(to.tree))) throw new IllegalArgumentException("Annotation order changed " + original);
            if (annotation.equals("Mixin")) count("Mixin");
            if (disabled || disabled(from.tree)) { count("RemapDisabled"); continue; }
            if (annotation.equals("Mixin")) {
                List<ExpressionTree> originalTypes = elements(attribute(from.tree, "value"));
                List<ExpressionTree> migratedTypes = elements(attribute(to.tree, "value"));
                if (originalTypes.size() != migratedTypes.size()) throw new IllegalArgumentException("Mixin class literal count changed " + original);
                for (int target = 0; target < originalTypes.size(); target++) {
                    String owner = source.internal(((MemberSelectTree) originalTypes.get(target)).getExpression().toString());
                    String actual = staging.internal(((MemberSelectTree) migratedTypes.get(target)).getExpression().toString());
                    String expected = classes.getOrDefault(owner, owner);
                    if (!yarnJar.contains(owner) || !mojmapJar.contains(expected) || !actual.equals(expected)) {
                        problem(source, from, owner, new IllegalArgumentException("Mixin class target mismatch actual="
                                + actual + " expected=" + expected));
                    }
                    count("Mixin.class");
                }
                strings(source, staging, from, to, "targets", targets, edits, "m");
            } else if (INJECTORS.contains(annotation)) {
                strings(source, staging, from, to, "method", targets, edits, "m");
            } else if (annotation.equals("At") && attribute(from.tree, "target") != null) {
                String at = string(attribute(from.tree, "value"));
                if (at.equals("NEW")) {
                    count("At.NEW");
                    String owner = string(attribute(from.tree, "target"));
                    if (!yarnJar.contains(owner)) {
                        problem(source, from, owner, new IllegalArgumentException("Missing NEW target " + owner));
                    } else {
                        String expected = classes.getOrDefault(owner, owner);
                        if (!mojmapJar.contains(expected)) throw new IllegalArgumentException("Missing Mojmap NEW target " + expected);
                        edit(staging, to, attribute(to.tree, "target"), expected, owner, edits);
                    }
                } else if (!at.equals("INVOKE") && !at.equals("INVOKE_ASSIGN") && !at.equals("FIELD")) {
                    problem(source, from, from.tree.toString(), new IllegalArgumentException("Unsupported At kind " + at));
                } else {
                    strings(source, staging, from, to, "target", targets, edits, at.equals("FIELD") ? "f" : "m");
                }
            } else if (annotation.equals("Accessor") || annotation.equals("Invoker")) {
                accessor(source, staging, from, to, targets, edits);
            } else if (annotation.equals("Shadow")) {
                shadow(source, staging, from, to, targets);
            }
        }
        if (!edits.isEmpty()) {
            count("ChangedFiles");
            edits.sort(Comparator.comparingInt(Edit::start).reversed());
            StringBuilder output = new StringBuilder(staging.text);
            int boundary = output.length();
            for (Edit edit : edits) {
                if (edit.end > boundary) throw new IllegalArgumentException("Overlapping edits " + original);
                output.replace(edit.start, edit.end, edit.replacement);
                boundary = edit.start;
            }
            if (apply) {
                if (!Files.readString(migrated).equals(staging.text)) throw new IOException("Concurrent edit " + migrated);
                Path temporary = Files.createTempFile(migrated.getParent(), ".mixin-selectors-", ".tmp");
                try {
                    Files.copy(migrated, temporary, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                    Files.writeString(temporary, output);
                    Files.move(temporary, migrated, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
        }
    }

    static String simple(AnnotationTree tree) {
        String type = tree.getAnnotationType().toString();
        return type.substring(type.lastIndexOf('.') + 1);
    }

    static ExpressionTree attribute(AnnotationTree annotation, String name) {
        for (ExpressionTree argument : annotation.getArguments()) {
            if (argument instanceof AssignmentTree assignment) {
                if (assignment.getVariable().toString().equals(name)) return assignment.getExpression();
            } else if (name.equals("value")) return argument;
        }
        return null;
    }

    static List<ExpressionTree> elements(ExpressionTree expression) {
        if (expression == null) return List.of();
        if (expression instanceof NewArrayTree array) return new ArrayList<>(array.getInitializers());
        return List.of(expression);
    }

    static String string(ExpressionTree expression) {
        if (expression instanceof LiteralTree literal && literal.getValue() instanceof String value) return value;
        throw new IllegalArgumentException("Expected string literal: " + expression);
    }

    static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
                .replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }

    static String json(Object object) {
        if (object instanceof Map<?, ?> map) {
            List<String> entries = new ArrayList<>();
            map.forEach((key, value) -> entries.add(quote(key.toString()) + ":" + json(value)));
            return "{" + String.join(",", entries) + "}";
        }
        if (object instanceof Collection<?> collection) return "[" + String.join(",", collection.stream().map(MigrateMixinSelectors::json).toList()) + "]";
        if (object instanceof Number || object instanceof Boolean) return object.toString();
        return quote(Objects.toString(object));
    }

    static void emit(Map<String, ?> record) { System.out.println(json(record)); }

    public static void main(String[] arguments) throws Exception {
        Map<String, Path> args = new TreeMap<>();
        boolean apply = false;
        for (int index = 0; index < arguments.length; index++) {
            if (arguments[index].equals("--apply")) apply = true;
            else args.put(arguments[index].substring(2), Path.of(arguments[++index]).toAbsolutePath().normalize());
        }
        Set<String> required = Set.of("source", "staging", "yarn-mappings", "mojmap-mappings", "yarn-jar", "mojmap-jar");
        if (!args.keySet().equals(required)) throw new IllegalArgumentException("Required options " + required);
        if (args.get("source").equals(args.get("staging"))) throw new IllegalArgumentException("Source and staging must differ");
        emit(Map.of("event", "runtime", "java", System.getProperty("java.version"),
                "classpath", System.getProperty("java.class.path")));
        for (String input : List.of("yarn-mappings", "mojmap-mappings", "yarn-jar", "mojmap-jar")) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var stream = Files.newInputStream(args.get(input))) {
                byte[] block = new byte[65536];
                int size;
                while ((size = stream.read(block)) != -1) digest.update(block, 0, size);
            }
            emit(Map.of("event", "input", "kind", input, "path", args.get(input).toString(),
                    "sha256", HexFormat.of().formatHex(digest.digest())));
        }
        var tool = new MigrateMixinSelectors(args);
        try (tool.yarnJar; tool.mojmapJar; var files = Files.walk(args.get("source"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).sorted().toList()) {
                tool.count("JavaFiles");
                tool.file(file, args.get("staging").resolve(args.get("source").relativize(file)), apply);
            }
        }
        emit(Map.of("event", "summary", "apply", apply, "changes", tool.changed,
                "unresolved", tool.unresolved, "counts", tool.counts));
        if (tool.unresolved > 0) System.exit(3);
        if (!apply && tool.changed > 0) System.exit(2);
    }
}
