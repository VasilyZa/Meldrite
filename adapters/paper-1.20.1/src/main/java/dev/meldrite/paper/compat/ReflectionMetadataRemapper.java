package dev.meldrite.paper.compat;

import java.lang.invoke.LambdaMetafactory;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.RecordComponentVisitor;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.AnnotationRemapper;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.FieldRemapper;
import org.objectweb.asm.commons.MethodRemapper;
import org.objectweb.asm.commons.RecordComponentRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.MethodNode;

/** Annotation strings are inputs to their consumer, rather than JVM symbolic type references. */
final class ReflectionMetadataRemapper extends ClassRemapper {
    private static final String SERIALIZED_LAMBDA = "java/lang/invoke/SerializedLambda";
    private static final String DESERIALIZER_DESCRIPTOR = "(Ljava/lang/invoke/SerializedLambda;)Ljava/lang/Object;";
    private static final String NORMALIZER_DESCRIPTOR =
            "(Ljava/lang/invoke/SerializedLambda;)Ljava/lang/invoke/SerializedLambda;";
    private static final String CAPTURES_DESCRIPTOR = "(Ljava/lang/invoke/SerializedLambda;)[Ljava/lang/Object;";
    private static final int LAMBDAS_PER_NORMALIZER = 32;
    private static final String[] METADATA_GETTERS = {
            "getFunctionalInterfaceClass", "getFunctionalInterfaceMethodName", "getFunctionalInterfaceMethodSignature",
            "getImplClass", "getImplMethodName", "getImplMethodSignature", "getInstantiatedMethodType"
    };
    private final Set<LambdaMetadata> serializableLambdas = new LinkedHashSet<>();
    private final Set<String> methodNames = new LinkedHashSet<>();
    private MethodNode deserializer;
    private boolean emittingDeserializer;
    private boolean interfaceType;

    ReflectionMetadataRemapper(ClassVisitor visitor, Remapper remapper) {
        super(org.objectweb.asm.Opcodes.ASM9, visitor, remapper);
    }

    @Override public void visit(int version, int access, String name, String signature,
                                String superName, String[] interfaces) {
        interfaceType = (access & Opcodes.ACC_INTERFACE) != 0;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                               String[] exceptions) {
        methodNames.add(name);
        if (name.equals("$deserializeLambda$") && descriptor.equals(DESERIALIZER_DESCRIPTOR)
                && (access & (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC))
                        == (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) {
            // A compiler may emit the deserializer before its lambda factories.
            deserializer = new MethodNode(Opcodes.ASM9, access, name, descriptor, signature, exceptions);
            return deserializer;
        }
        return super.visitMethod(access, name, descriptor, signature, exceptions);
    }

    @Override public void visitEnd() {
        if (deserializer != null) {
            emittingDeserializer = !serializableLambdas.isEmpty();
            try {
                if (emittingDeserializer) writeDeserializer();
                else emitDeserializer(deserializer.name, deserializer.access);
            } finally {
                emittingDeserializer = false;
            }
        }
        super.visitEnd();
    }

    @Override protected AnnotationVisitor createAnnotationRemapper(String descriptor, AnnotationVisitor visitor) {
        return annotation(descriptor, visitor, remapper);
    }

    @Override protected FieldVisitor createFieldRemapper(FieldVisitor visitor) {
        return new FieldRemapper(visitor, remapper) {
            @Override protected AnnotationVisitor createAnnotationRemapper(String descriptor, AnnotationVisitor visitor) {
                return annotation(descriptor, visitor, remapper);
            }
        };
    }

    @Override protected MethodVisitor createMethodRemapper(MethodVisitor visitor) {
        boolean normalizeLambda = emittingDeserializer;
        return new MethodRemapper(visitor, remapper) {
            @Override public void visitLdcInsn(Object value) {
                if (normalizeLambda && value instanceof String) {
                    // Keep the compiler's source-name checks and hash-switch buckets together.
                    mv.visitLdcInsn(value);
                } else {
                    super.visitLdcInsn(value);
                }
            }

            @Override public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap,
                                                          Object... arguments) {
                if (bootstrap.getTag() == Opcodes.H_INVOKESTATIC
                        && bootstrap.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                        && (bootstrap.getName().equals("metafactory") || bootstrap.getName().equals("altMetafactory"))
                        && arguments.length >= 3 && arguments[0] instanceof Type method
                        && method.getSort() == Type.METHOD) {
                    Type contract = Type.getReturnType(descriptor);
                    if (contract.getSort() == Type.OBJECT) {
                        if (!normalizeLambda && bootstrap.getName().equals("altMetafactory")
                                && arguments.length >= 4 && arguments[1] instanceof Handle implementation
                                && arguments[2] instanceof Type instantiated && instantiated.getSort() == Type.METHOD
                                && arguments[3] instanceof Integer flags
                                && (flags & LambdaMetafactory.FLAG_SERIALIZABLE) != 0) {
                            serializableLambdas.add(new LambdaMetadata(contract.getInternalName(), name,
                                    method.getDescriptor(), implementation, instantiated.getDescriptor(),
                                    Type.getArgumentTypes(descriptor).length));
                        }
                        // The call-site name implements the source interface's SAM.
                        // Its descriptor comes from the bootstrap, not the captured arguments.
                        name = remapper.mapMethodName(contract.getInternalName(), name, method.getDescriptor());
                    }
                }
                super.visitInvokeDynamicInsn(name, descriptor, bootstrap, arguments);
            }

            @Override protected AnnotationVisitor createAnnotationRemapper(String descriptor, AnnotationVisitor visitor) {
                return annotation(descriptor, visitor, remapper);
            }
        };
    }

    private void writeDeserializer() {
        String body = uniqueMethodName("$meldrite$deserializeLambda");
        String captures = serializableLambdas.stream().anyMatch(lambda -> lambda.captures() > 0)
                ? uniqueMethodName("$meldrite$lambdaCaptures") : null;
        // Java 8 interfaces require public static helpers. Keep the compiler's visibility.
        int access = Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC
                | (deserializer.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED
                        | Opcodes.ACC_STRICT));
        emitDeserializer(body, access);

        List<LambdaMetadata> lambdas = List.copyOf(serializableLambdas);
        List<String> normalizers = new ArrayList<>();
        for (int start = 0; start < lambdas.size(); start += LAMBDAS_PER_NORMALIZER) {
            String name = uniqueMethodName("$meldrite$normalizeLambda");
            normalizers.add(name);
            MethodVisitor visitor = super.visitMethod(access, name, NORMALIZER_DESCRIPTOR, null, null);
            writeLambdaNormalization(visitor, lambdas.subList(start,
                    Math.min(start + LAMBDAS_PER_NORMALIZER, lambdas.size())), captures);
        }
        if (captures != null) writeCapturedArguments(super.visitMethod(access, captures, CAPTURES_DESCRIPTOR, null, null));

        // Leave the compiler's body at its original size. The original entry keeps its
        // annotations and signature while a small wrapper selects normalized metadata.
        deserializer.instructions.clear();
        deserializer.tryCatchBlocks.clear();
        deserializer.localVariables = null;
        deserializer.visibleLocalVariableAnnotations = null;
        deserializer.invisibleLocalVariableAnnotations = null;
        deserializer.visitCode();
        Label matched = new Label();
        for (String name : normalizers) {
            deserializer.visitVarInsn(Opcodes.ALOAD, 0);
            deserializer.visitMethodInsn(Opcodes.INVOKESTATIC, className, name, NORMALIZER_DESCRIPTOR, interfaceType);
            deserializer.visitInsn(Opcodes.DUP);
            deserializer.visitJumpInsn(Opcodes.IFNONNULL, matched);
            deserializer.visitInsn(Opcodes.POP);
        }
        deserializer.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        deserializer.visitInsn(Opcodes.DUP);
        deserializer.visitLdcInsn("Invalid lambda deserialization");
        deserializer.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
                "(Ljava/lang/String;)V", false);
        deserializer.visitInsn(Opcodes.ATHROW);
        deserializer.visitLabel(matched);
        deserializer.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {SERIALIZED_LAMBDA});
        deserializer.visitMethodInsn(Opcodes.INVOKESTATIC, className, body, DESERIALIZER_DESCRIPTOR, interfaceType);
        deserializer.visitInsn(Opcodes.ARETURN);
        deserializer.visitMaxs(3, 1);
        deserializer.visitEnd();
        emitDeserializer(deserializer.name, deserializer.access);
    }

    private void emitDeserializer(String name, int access) {
        deserializer.accept(super.visitMethod(access, name, deserializer.desc, deserializer.signature,
                deserializer.exceptions.toArray(String[]::new)));
    }

    private String uniqueMethodName(String prefix) {
        String name = prefix;
        int suffix = 1;
        while (!methodNames.add(name)) {
            name = prefix + "$" + suffix;
            suffix++;
        }
        return name;
    }

    private void writeLambdaNormalization(MethodVisitor visitor, List<LambdaMetadata> lambdas, String captures) {
        visitor.visitCode();
        for (LambdaMetadata source : lambdas) {
            LambdaMetadata runtime = new LambdaMetadata(remapper.mapType(source.contract()),
                    remapper.mapMethodName(source.contract(), source.method(), source.signature()),
                    remapper.mapMethodDesc(source.signature()), (Handle) remapper.mapValue(source.implementation()),
                    remapper.mapMethodDesc(source.instantiated()), source.captures());
            Label next = new Label();
            writeStringCheck(visitor, next, "getCapturingClass", remapper.mapType(className));
            String[] runtimeValues = runtime.values();
            for (int index = 0; index < METADATA_GETTERS.length; index++) {
                writeStringCheck(visitor, next, METADATA_GETTERS[index], runtimeValues[index]);
            }
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERIALIZED_LAMBDA, "getImplMethodKind", "()I", false);
            visitor.visitLdcInsn(runtime.implementation().getTag());
            visitor.visitJumpInsn(Opcodes.IF_ICMPNE, next);
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERIALIZED_LAMBDA, "getCapturedArgCount", "()I", false);
            visitor.visitLdcInsn(source.captures());
            visitor.visitJumpInsn(Opcodes.IF_ICMPNE, next);

            // Only the deserializer sees source metadata. Captures retain their runtime objects,
            // and the original invokedynamic instructions still create the remapped lambda.
            visitor.visitTypeInsn(Opcodes.NEW, SERIALIZED_LAMBDA);
            visitor.visitInsn(Opcodes.DUP);
            visitor.visitLdcInsn(Type.getObjectType(className));
            String[] sourceValues = source.values();
            for (int index = 0; index < sourceValues.length; index++) {
                if (index == 3) visitor.visitLdcInsn(source.implementation().getTag());
                visitor.visitLdcInsn(sourceValues[index]);
            }
            if (source.captures() == 0) {
                visitor.visitInsn(Opcodes.ICONST_0);
                visitor.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
            } else {
                visitor.visitVarInsn(Opcodes.ALOAD, 0);
                visitor.visitMethodInsn(Opcodes.INVOKESTATIC, className, captures, CAPTURES_DESCRIPTOR, interfaceType);
            }
            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, SERIALIZED_LAMBDA, "<init>",
                    "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I"
                            + "Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)V",
                    false);
            visitor.visitInsn(Opcodes.ARETURN);
            visitor.visitLabel(next);
            visitor.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
        visitor.visitInsn(Opcodes.ACONST_NULL);
        visitor.visitInsn(Opcodes.ARETURN);
        visitor.visitMaxs(12, 1);
        visitor.visitEnd();
    }

    private static void writeCapturedArguments(MethodVisitor visitor) {
        visitor.visitCode();
        visitor.visitVarInsn(Opcodes.ALOAD, 0);
        visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERIALIZED_LAMBDA, "getCapturedArgCount", "()I", false);
        visitor.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
        visitor.visitVarInsn(Opcodes.ASTORE, 1);
        visitor.visitInsn(Opcodes.ICONST_0);
        visitor.visitVarInsn(Opcodes.ISTORE, 2);
        Label loop = new Label();
        Label done = new Label();
        visitor.visitLabel(loop);
        visitor.visitFrame(Opcodes.F_APPEND, 2, new Object[] {"[Ljava/lang/Object;", Opcodes.INTEGER}, 0, null);
        visitor.visitVarInsn(Opcodes.ILOAD, 2);
        visitor.visitVarInsn(Opcodes.ALOAD, 1);
        visitor.visitInsn(Opcodes.ARRAYLENGTH);
        visitor.visitJumpInsn(Opcodes.IF_ICMPGE, done);
        visitor.visitVarInsn(Opcodes.ALOAD, 1);
        visitor.visitVarInsn(Opcodes.ILOAD, 2);
        visitor.visitVarInsn(Opcodes.ALOAD, 0);
        visitor.visitVarInsn(Opcodes.ILOAD, 2);
        visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERIALIZED_LAMBDA, "getCapturedArg",
                "(I)Ljava/lang/Object;", false);
        visitor.visitInsn(Opcodes.AASTORE);
        visitor.visitIincInsn(2, 1);
        visitor.visitJumpInsn(Opcodes.GOTO, loop);
        visitor.visitLabel(done);
        visitor.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        visitor.visitVarInsn(Opcodes.ALOAD, 1);
        visitor.visitInsn(Opcodes.ARETURN);
        visitor.visitMaxs(4, 3);
        visitor.visitEnd();
    }

    private static void writeStringCheck(MethodVisitor visitor, Label failure, String getter, String expected) {
        visitor.visitLdcInsn(expected);
        visitor.visitVarInsn(Opcodes.ALOAD, 0);
        visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERIALIZED_LAMBDA, getter, "()Ljava/lang/String;", false);
        visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false);
        visitor.visitJumpInsn(Opcodes.IFEQ, failure);
    }

    private record LambdaMetadata(String contract, String method, String signature, Handle implementation,
                                  String instantiated, int captures) {
        String[] values() {
            return new String[] {contract, method, signature, implementation.getOwner(), implementation.getName(),
                    implementation.getDesc(), instantiated};
        }
    }

    @Override protected RecordComponentVisitor createRecordComponentRemapper(RecordComponentVisitor visitor) {
        return new RecordComponentRemapper(visitor, remapper) {
            @Override protected AnnotationVisitor createAnnotationRemapper(String descriptor, AnnotationVisitor visitor) {
                return annotation(descriptor, visitor, remapper);
            }
        };
    }

    private static AnnotationVisitor annotation(String descriptor, AnnotationVisitor visitor, Remapper remapper) {
        return new AnnotationRemapper(descriptor, visitor, remapper) {
            @Override public void visit(String name, Object value) {
                if (value instanceof String) {
                    av.visit(descriptor == null ? name : remapper.mapAnnotationAttributeName(descriptor, name), value);
                } else {
                    super.visit(name, value);
                }
            }

            @Override protected AnnotationVisitor createAnnotationRemapper(String descriptor, AnnotationVisitor visitor) {
                return annotation(descriptor, visitor, remapper);
            }
        };
    }
}
