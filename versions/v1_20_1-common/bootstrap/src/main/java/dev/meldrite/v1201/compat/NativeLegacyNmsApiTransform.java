package dev.meldrite.v1201.compat;

import dev.meldrite.paper.compat.LegacyMappings;
import java.util.function.Supplier;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Installs legacy native ABI members using the active Loader's runtime symbols. */
public final class NativeLegacyNmsApiTransform {
    private static final String NBT_IO = "dev/meldrite/v1201/compat/NativeNbtIo";
    private static final String SERVER_ACCESS = "dev/meldrite/v1201/runtime/ServerSingletonAccess";

    private NativeLegacyNmsApiTransform() { }

    /** Returns whether this is an alias anchor, resolving Loader symbols only when needed. */
    public static boolean apply(ClassNode target, String mixinClassName,
                                Supplier<? extends LegacyMappings.RuntimeNamespace> runtime) {
        String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        switch (mixin) {
            case "ChunkSectionCollisionCacheMixin" -> {
                // Expose the decoder here because Mixin rejects added public static methods.
                addStaticForwarder(target, "getKnownBlockInfo", "(IJ)J", target.name,
                        "meldrite$extractKnownBlockInfo");
                addPaperChunkSectionConstructor(target, runtime.get());
            }
            case "LegacyPlayerListPacketAliasesMixin" -> addPlayerListConstructors(target, runtime.get());
            case "ServerSingletonMixin" -> addStaticForwarder(target, "getServer",
                    "()L" + target.name + ";", SERVER_ACCESS, "getServer");
            case "LegacyLiteralTextAliasesMixin" -> {
                var mappings = runtime.get();
                NativeLiteralTextApiTransform.apply(target,
                        mappings.className("net/minecraft/class_2585"),
                        mappings.className("net/minecraft/class_7417"),
                        mappings.className("net/minecraft/class_2583"),
                        mappings.fieldName("net/minecraft/class_2583", "field_24360", "Lnet/minecraft/class_2583;"));
            }
            case "LegacyNbtStringAliasesMixin" -> {
                var mappings = runtime.get();
                String stringTag = mappings.className("net/minecraft/class_2519");
                String factory = mappings.methodName("net/minecraft/class_2519", "method_23256",
                        "(Ljava/lang/String;)Lnet/minecraft/class_2519;");
                addStaticForwarder(target, "a", "(Ljava/lang/String;)L" + stringTag + ";", target.name, factory);
            }
            case "LegacyStringNbtReaderAliasesMixin" -> {
                var mappings = runtime.get();
                String compound = mappings.className("net/minecraft/class_2487");
                String parser = mappings.methodName("net/minecraft/class_2522", "method_10718",
                        "(Ljava/lang/String;)Lnet/minecraft/class_2487;");
                addStaticForwarder(target, "a", "(Ljava/lang/String;)L" + compound + ";", target.name, parser);
            }
            case "LegacyNbtIoAliasesMixin" -> {
                var mappings = runtime.get();
                String compound = mappings.className("net/minecraft/class_2487");
                String tracker = mappings.className("net/minecraft/class_2505");
                addStaticForwarder(target, "readCompressed",
                        "(Ljava/nio/file/Path;L" + tracker + ";)L" + compound + ";", NBT_IO, "readCompressed");
            }
            case "LegacyNbtTagSizeTrackerAliasesMixin" -> addStaticForwarder(target, "unlimitedHeap",
                    "()L" + runtime.get().className("net/minecraft/class_2505") + ";", NBT_IO, "unlimitedHeap");
            case "NativeSectionBlockPacketMixin" -> {
                var mappings = runtime.get();
                NativeSectionBlockPacketConstructorTransform.apply(target,
                        new NativeSectionBlockPacketConstructorTransform.Symbols(
                                mappings.className("net/minecraft/class_2637"),
                                mappings.className("net/minecraft/class_4076"),
                                mappings.className("net/minecraft/class_2680"),
                                mappings.fieldName("net/minecraft/class_2637", "field_26345", "Lnet/minecraft/class_4076;"),
                                mappings.fieldName("net/minecraft/class_2637", "field_26346", "[S"),
                                mappings.fieldName("net/minecraft/class_2637", "field_26347", "[Lnet/minecraft/class_2680;")));
            }
            default -> { return false; }
        }
        return true;
    }

    public static void addStaticForwarder(ClassNode target, String alias, String descriptor,
                                           String owner, String targetMethod) {
        if (target.methods.stream().anyMatch(method -> alias.equals(method.name)
                && descriptor.equals(method.desc))) return;
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                alias, descriptor, null, null);
        int slot = 0;
        for (Type argument : Type.getArgumentTypes(descriptor)) {
            method.instructions.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
            slot += argument.getSize();
        }
        Type returnType = Type.getReturnType(descriptor);
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, targetMethod, descriptor, false));
        method.instructions.add(new InsnNode(returnType.getOpcode(Opcodes.IRETURN)));
        method.maxStack = Math.max(slot, returnType.getSize());
        method.maxLocals = slot;
        target.methods.add(method);
    }

    /** Paper narrows the biome palette parameter; retain both native palette identities and recount. */
    private static void addPaperChunkSectionConstructor(ClassNode target, LegacyMappings.RuntimeNamespace mappings) {
        String palette = "L" + mappings.className("net/minecraft/class_2841") + ";";
        String readable = "L" + mappings.className("net/minecraft/class_7522") + ";";
        String descriptor = "(" + palette + palette + ")V";
        if (target.methods.stream().anyMatch(method -> "<init>".equals(method.name)
                && descriptor.equals(method.desc))) return;
        MethodNode constructor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", descriptor, null, null);
        constructor.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        constructor.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        constructor.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        constructor.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, target.name, "<init>",
                "(" + palette + readable + ")V", false));
        constructor.instructions.add(new InsnNode(Opcodes.RETURN));
        constructor.maxStack = 3;
        constructor.maxLocals = 3;
        target.methods.add(constructor);
    }

    private static void addPlayerListConstructors(ClassNode target, LegacyMappings.RuntimeNamespace mappings) {
        String action = mappings.className("net/minecraft/class_2703$class_5893");
        String player = mappings.className("net/minecraft/class_3222");
        String arrayDescriptor = "(L" + action + ";[L" + player + ";)V";
        if (target.methods.stream().noneMatch(method -> "<init>".equals(method.name)
                && arrayDescriptor.equals(method.desc))) {
            MethodNode constructor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", arrayDescriptor, null, null);
            InsnList instructions = constructor.instructions;
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/EnumSet", "of",
                    "(Ljava/lang/Enum;)Ljava/util/EnumSet;", false));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
            instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Arrays", "asList",
                    "([Ljava/lang/Object;)Ljava/util/List;", false));
            instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, target.name, "<init>",
                    "(Ljava/util/EnumSet;Ljava/util/Collection;)V", false));
            instructions.add(new InsnNode(Opcodes.RETURN));
            constructor.maxStack = 3;
            constructor.maxLocals = 3;
            target.methods.add(constructor);
        }

        String entry = mappings.className("net/minecraft/class_2703$class_2705");
        String listDescriptor = "(Ljava/util/EnumSet;Ljava/util/List;)V";
        if (target.methods.stream().noneMatch(method -> "<init>".equals(method.name)
                && listDescriptor.equals(method.desc))) {
            String actionsField = mappings.fieldName("net/minecraft/class_2703", "field_40698", "Ljava/util/EnumSet;");
            String entriesField = mappings.fieldName("net/minecraft/class_2703", "field_12369", "Ljava/util/List;");
            String signature = "(Ljava/util/EnumSet<L" + action + ";>;Ljava/util/List<L" + entry + ";>;)V";
            MethodNode constructor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", listDescriptor, signature, null);
            InsnList instructions = constructor.instructions;
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, target.name, actionsField, "Ljava/util/EnumSet;"));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
            instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, target.name, entriesField, "Ljava/util/List;"));
            instructions.add(new InsnNode(Opcodes.RETURN));
            constructor.maxStack = 2;
            constructor.maxLocals = 3;
            target.methods.add(constructor);
        }

        String entryDescriptor = "(Ljava/util/EnumSet;L" + entry + ";)V";
        if (target.methods.stream().noneMatch(method -> "<init>".equals(method.name)
                && entryDescriptor.equals(method.desc))) {
            String signature = "(Ljava/util/EnumSet<L" + action + ";>;L" + entry + ";)V";
            MethodNode constructor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", entryDescriptor, signature, null);
            InsnList instructions = constructor.instructions;
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
            instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/List", "of",
                    "(Ljava/lang/Object;)Ljava/util/List;", true));
            instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, target.name, "<init>", listDescriptor, false));
            instructions.add(new InsnNode(Opcodes.RETURN));
            constructor.maxStack = 3;
            constructor.maxLocals = 3;
            target.methods.add(constructor);
        }
    }
}
