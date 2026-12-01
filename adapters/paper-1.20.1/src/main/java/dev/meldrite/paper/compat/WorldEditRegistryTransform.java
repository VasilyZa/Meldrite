package dev.meldrite.paper.compat;

import dev.meldrite.plugin.spi.ClassTransform;
import dev.meldrite.plugin.spi.TransformContext;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Lets WorldEdit resolve full registry keys through the server's Material projection. */
public final class WorldEditRegistryTransform implements ClassTransform {
    private static final String ADAPTER = "com/sk89q/worldedit/bukkit/BukkitAdapter";
    private static final Set<String> TYPES = Set.of(
            "com/sk89q/worldedit/world/block/BlockType", "com/sk89q/worldedit/world/item/ItemType");

    @Override public byte[] apply(byte[] source, TransformContext context) {
        var reader = new ClassReader(source);
        if (!reader.getClassName().equals(ADAPTER)) return source;
        var writer = new ClassWriter(reader, 0);
        boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String descriptor,
                    String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (!name.equals("adapt") || (access & Opcodes.ACC_STATIC) == 0) return method;
                for (String type : TYPES) {
                    if (!descriptor.equals("(L" + type + ";)Lorg/bukkit/Material;")) continue;
                    method.visitCode();
                    method.visitVarInsn(Opcodes.ALOAD, 0);
                    method.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Objects", "requireNonNull",
                            "(Ljava/lang/Object;)Ljava/lang/Object;", false);
                    method.visitInsn(Opcodes.POP);
                    method.visitVarInsn(Opcodes.ALOAD, 0);
                    method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, type, "getId", "()Ljava/lang/String;", false);
                    method.visitMethodInsn(Opcodes.INVOKESTATIC, "org/bukkit/Material", "matchMaterial",
                            "(Ljava/lang/String;)Lorg/bukkit/Material;", false);
                    method.visitInsn(Opcodes.ARETURN);
                    method.visitMaxs(1, 1);
                    method.visitEnd();
                    changed[0] = true;
                    return null;
                }
                return method;
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : source;
    }
}
