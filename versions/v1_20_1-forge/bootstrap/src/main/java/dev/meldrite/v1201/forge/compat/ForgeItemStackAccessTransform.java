package dev.meldrite.v1201.forge.compat;

import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Binds the shared mutable accessor to Forge's transactional item/provider update. */
public final class ForgeItemStackAccessTransform {
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String ITEM = "Lnet/minecraft/world/item/Item;";
    private static final String DELEGATE = "Lnet/minecraft/core/Holder$Reference;";

    private ForgeItemStackAccessTransform() { }

    /** Called from the configuration plugin's postApply after ItemStackPaperAccessMixin. */
    public static void apply(ClassNode target) {
        if (!STACK.equals(target.name)) throw new IllegalArgumentException("FORGE_ITEM_ACCESS_TARGET: " + target.name);
        List<MethodNode> setters = target.methods.stream()
                .filter(method -> method.name.equals("meldrite$setItem") && method.desc.equals("(" + ITEM + ")V"))
                .toList();
        if (setters.size() != 1) throw new IllegalStateException("FORGE_ITEM_ACCESS_SETTER_COUNT: " + setters.size());
        MethodNode setter = setters.get(0);
        if ((setter.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0
                || !setter.tryCatchBlocks.isEmpty()) {
            throw new IllegalStateException("FORGE_ITEM_ACCESS_SETTER_SHAPE");
        }
        List<AbstractInsnNode> code = Arrays.stream(setter.instructions.toArray())
                .filter(instruction -> instruction.getOpcode() >= 0).toList();
        InsnList replacement = new InsnList();
        replacement.add(new VarInsnNode(Opcodes.ALOAD, 0));
        replacement.add(new VarInsnNode(Opcodes.ALOAD, 1));
        replacement.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE,
                "dev/meldrite/v1201/compat/NativeItemExtensions$Access", "meldrite$changeItem", "(" + ITEM + ")V", true));
        replacement.add(new InsnNode(Opcodes.RETURN));
        if (matches(code, replacement)) return;
        List<FieldInsnNode> itemWrites = code.stream().filter(FieldInsnNode.class::isInstance)
                .map(FieldInsnNode.class::cast)
                .filter(field -> field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(STACK) && field.desc.equals(ITEM))
                .toList();
        if (itemWrites.size() != 1) throw new IllegalStateException("FORGE_ITEM_ACCESS_ITEM_WRITE_COUNT: " + itemWrites.size());
        String itemName = itemWrites.get(0).name;
        FieldNode item = target.fields.stream().filter(field -> field.name.equals(itemName) && field.desc.equals(ITEM))
                .findFirst().orElseThrow(() -> new IllegalStateException("FORGE_ITEM_ACCESS_ITEM_FIELD"));
        FieldNode delegate = target.fields.stream().filter(field -> field.name.equals("delegate") && field.desc.equals(DELEGATE))
                .findFirst().orElseThrow(() -> new IllegalStateException("FORGE_ITEM_ACCESS_DELEGATE_FIELD"));
        if (((item.access | delegate.access) & Opcodes.ACC_STATIC) != 0) {
            throw new IllegalStateException("FORGE_ITEM_ACCESS_STATIC_FIELD");
        }

        InsnList original = new InsnList();
        original.add(new VarInsnNode(Opcodes.ALOAD, 0));
        original.add(new VarInsnNode(Opcodes.ALOAD, 1));
        original.add(new FieldInsnNode(Opcodes.PUTFIELD, STACK, itemName, ITEM));
        original.add(new InsnNode(Opcodes.RETURN));

        if (!matches(code, original)) {
            throw new IllegalStateException("FORGE_ITEM_ACCESS_UNEXPECTED_SETTER");
        }

        item.access &= ~Opcodes.ACC_FINAL;
        delegate.access &= ~Opcodes.ACC_FINAL;
        setter.instructions = replacement;
        setter.localVariables = null;
        setter.visibleLocalVariableAnnotations = null;
        setter.invisibleLocalVariableAnnotations = null;
        setter.maxStack = 2;
        setter.maxLocals = 2;
    }

    private static boolean matches(List<AbstractInsnNode> actual, InsnList expected) {
        if (actual.size() != expected.size()) return false;
        AbstractInsnNode[] instructions = expected.toArray();
        for (int index = 0; index < instructions.length; index++) {
            AbstractInsnNode left = actual.get(index);
            AbstractInsnNode right = instructions[index];
            if (left.getOpcode() != right.getOpcode()) return false;
            if (right instanceof VarInsnNode variable && (!(left instanceof VarInsnNode other) || variable.var != other.var)) return false;
            if (right instanceof FieldInsnNode field && (!(left instanceof FieldInsnNode other)
                    || !field.owner.equals(other.owner) || !field.name.equals(other.name) || !field.desc.equals(other.desc))) return false;
            if (right instanceof MethodInsnNode method && (!(left instanceof MethodInsnNode other)
                    || !method.owner.equals(other.owner) || !method.name.equals(other.name)
                    || !method.desc.equals(other.desc) || method.itf != other.itf)) return false;
        }
        return true;
    }
}
