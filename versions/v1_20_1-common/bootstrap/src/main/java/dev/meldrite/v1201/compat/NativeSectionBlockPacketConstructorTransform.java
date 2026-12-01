package dev.meldrite.v1201.compat;

import java.util.Objects;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Adds Paper's native section-block packet constructor to the mapped Minecraft packet class. */
public final class NativeSectionBlockPacketConstructorTransform {
    public record Symbols(String packet, String sectionPos, String blockState,
                          String sectionField, String positionsField, String statesField) { }
    private static final String SHORT_SET = "it/unimi/dsi/fastutil/shorts/ShortSet";
    private static final String SHORT_COLLECTION = "it/unimi/dsi/fastutil/shorts/ShortCollection";

    private NativeSectionBlockPacketConstructorTransform() { }

    public static void apply(ClassNode target, Symbols symbols) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(symbols, "symbols");

        String packet = internalName(symbols.packet());
        if (!target.name.equals(packet)) {
            throw new IllegalArgumentException("Expected section-block update packet, got " + target.name);
        }
        String sectionPos = internalName(symbols.sectionPos());
        String blockState = internalName(symbols.blockState());
        String sectionDescriptor = "L" + sectionPos + ";";
        String statesDescriptor = "[L" + blockState + ";";
        String descriptor = "(" + sectionDescriptor + "L" + SHORT_SET + ";" + statesDescriptor + ")V";
        if (target.methods.stream().anyMatch(method -> "<init>".equals(method.name) && descriptor.equals(method.desc))) return;

        String sectionField = symbols.sectionField();
        String positionsField = symbols.positionsField();
        String statesField = symbols.statesField();
        MethodNode constructor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", descriptor, null, null);
        InsnList instructions = constructor.instructions;
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, packet, sectionField, sectionDescriptor));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, SHORT_COLLECTION, "toShortArray", "()[S", true));
        instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, packet, positionsField, "[S"));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, packet, statesField, statesDescriptor));
        instructions.add(new InsnNode(Opcodes.RETURN));
        constructor.maxStack = 2;
        constructor.maxLocals = 4;
        target.methods.add(constructor);
    }

    private static String internalName(String name) { return name.replace('.', '/'); }
}
