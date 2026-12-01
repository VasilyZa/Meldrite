package dev.meldrite.v1201.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Updates the authoritative API classes before their enum and registry caches are initialized. */
public final class NativeRegistryApiTransform {
    private static final String ENTITY_TYPE = "org/bukkit/entity/EntityType";
    private static final String ATTRIBUTE = "org/bukkit/attribute/Attribute";
    private static final String SOUND = "org/bukkit/Sound";
    private static final String ART = "org/bukkit/Art";
    private static final String BIOME = "org/bukkit/block/Biome";
    private static final String VILLAGER_PROFESSION = "org/bukkit/entity/Villager$Profession";
    private static final String VILLAGER_TYPE = "org/bukkit/entity/Villager$Type";
    private static final String FROG_VARIANT = "org/bukkit/entity/Frog$Variant";
    private static final String REGISTRY = "org/bukkit/Registry";
    private static final String SIMPLE_REGISTRY = "org/bukkit/Registry$SimpleRegistry";
    private static final String ENCHANTMENT_TARGET = "org/bukkit/enchantments/EnchantmentTarget";
    private static final String ITEM_RARITY = "io/papermc/paper/inventory/ItemRarity";
    private static final String CREATIVE_CATEGORY = "org/bukkit/inventory/CreativeCategory";
    private static final String PROJECTION = "dev/meldrite/v1201/compat/NativeEntityTypeProjection";
    private static final String ENUM_PROJECTION = "dev/meldrite/v1201/compat/NativeRegistryEnumProjection";
    private static final String MARKER = "meldrite$nativeRegistryProjection";

    private NativeRegistryApiTransform() { }

    public static void apply(ClassNode target) {
        if (!ENTITY_TYPE.equals(target.name) && !REGISTRY.equals(target.name)
                && !ATTRIBUTE.equals(target.name) && !VILLAGER_PROFESSION.equals(target.name) && !BIOME.equals(target.name)
                && !ITEM_RARITY.equals(target.name) && !CREATIVE_CATEGORY.equals(target.name)
                && !target.name.startsWith(ENCHANTMENT_TARGET + "$")) {
            throw new IllegalArgumentException("Unsupported native registry API transform target: " + target.name);
        }
        if (target.methods.stream().anyMatch(method -> method.name.equals(MARKER))) return;
        if (ENTITY_TYPE.equals(target.name)) {
            MethodNode fromName = target.methods.stream()
                    .filter(method -> method.name.equals("fromName") && method.desc.equals("(Ljava/lang/String;)L" + ENTITY_TYPE + ";"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unsupported Paper EntityType.fromName layout"));
            injectLookup(fromName, PROJECTION, "match", "Ljava/lang/String;", ENTITY_TYPE);
        } else if (ATTRIBUTE.equals(target.name) || VILLAGER_PROFESSION.equals(target.name) || BIOME.equals(target.name)) {
            MethodNode translation = target.methods.stream()
                    .filter(method -> method.name.equals("translationKey") && method.desc.equals("()Ljava/lang/String;"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unsupported Paper " + target.name + ".translationKey layout"));
            String lookup = switch (target.name) {
                case ATTRIBUTE -> "attributeTranslationKey";
                case BIOME -> "biomeTranslationKey";
                default -> "professionTranslationKey";
            };
            injectLookup(translation, ENUM_PROJECTION, lookup, "L" + target.name + ";", "java/lang/String");
        } else if (ITEM_RARITY.equals(target.name)) {
            MethodNode color = target.methods.stream()
                    .filter(method -> method.name.equals("getColor") && method.desc.equals("()Lnet/kyori/adventure/text/format/TextColor;"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unsupported Paper ItemRarity.getColor layout"));
            injectLookup(color, "dev/meldrite/v1201/compat/NativeItemRarityProjection", "color",
                    "L" + ITEM_RARITY + ";", "net/kyori/adventure/text/format/TextColor");
        } else if (CREATIVE_CATEGORY.equals(target.name)) {
            MethodNode translation = target.methods.stream()
                    .filter(method -> method.name.equals("translationKey") && method.desc.equals("()Ljava/lang/String;"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unsupported Paper CreativeCategory.translationKey layout"));
            injectLookup(translation, "dev/meldrite/v1201/compat/NativeCreativeCategoryProjection", "translationKey",
                    "L" + CREATIVE_CATEGORY + ";", "java/lang/String");
        } else if (target.name.startsWith(ENCHANTMENT_TARGET + "$")) {
            MethodNode includes = target.methods.stream()
                    .filter(method -> method.name.equals("includes") && method.desc.equals("(Lorg/bukkit/Material;)Z"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unsupported Paper " + target.name + ".includes layout"));
            injectEnchantmentTarget(includes);
        } else {
            MethodNode initializer = target.methods.stream().filter(method -> method.name.equals("<clinit>"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Paper Registry has no initializer"));
            replaceRegistry(initializer, "ENTITY_TYPE", ENTITY_TYPE, PROJECTION, "createRegistry", true);
            replaceRegistry(initializer, "ART", ART, ENUM_PROJECTION, "createArtRegistry", false);
            replaceRegistry(initializer, "FLUID", "org/bukkit/Fluid", ENUM_PROJECTION, "createFluidRegistry", false);
            replaceRegistry(initializer, "STATISTIC", "org/bukkit/Statistic",
                    "dev/meldrite/v1201/compat/NativeStatisticProjection", "createRegistry", false);
            replaceRegistry(initializer, "BIOME", BIOME, ENUM_PROJECTION, "createBiomeRegistry", false);
            replaceRegistry(initializer, "SOUNDS", SOUND, ENUM_PROJECTION, "createSoundRegistry", false);
            replaceRegistry(initializer, "ATTRIBUTE", ATTRIBUTE, ENUM_PROJECTION, "createAttributeRegistry", false);
            replaceRegistry(initializer, "VILLAGER_PROFESSION", VILLAGER_PROFESSION, ENUM_PROJECTION, "createVillagerProfessionRegistry", false);
            replaceRegistry(initializer, "VILLAGER_TYPE", VILLAGER_TYPE, ENUM_PROJECTION, "createVillagerTypeRegistry", false);
            replaceRegistry(initializer, "FROG_VARIANT", FROG_VARIANT, ENUM_PROJECTION, "createFrogVariantRegistry", false);
        }
        MethodNode marker = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, MARKER, "()V", null, null);
        marker.instructions.add(new InsnNode(Opcodes.RETURN));
        target.methods.add(marker);
    }

    private static void injectEnchantmentTarget(MethodNode method) {
        InsnList code = new InsnList();
        LabelNode original = new LabelNode();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "dev/meldrite/v1201/compat/NativeEnchantmentTargetProjection", "includes",
                "(L" + ENCHANTMENT_TARGET + ";Lorg/bukkit/Material;)Ljava/lang/Boolean;", false));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new JumpInsnNode(Opcodes.IFNULL, original));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Boolean", "booleanValue", "()Z", false));
        code.add(new InsnNode(Opcodes.IRETURN));
        code.add(original);
        code.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[]{"java/lang/Boolean"}));
        code.add(new InsnNode(Opcodes.POP));
        method.instructions.insert(code);
        method.maxStack = Math.max(method.maxStack, 2);
    }

    private static void injectLookup(MethodNode method, String owner, String name, String argument, String result) {
        InsnList code = new InsnList();
        LabelNode original = new LabelNode();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, "(" + argument + ")L" + result + ";", false));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new JumpInsnNode(Opcodes.IFNULL, original));
        code.add(new InsnNode(Opcodes.ARETURN));
        code.add(original);
        code.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[]{result}));
        code.add(new InsnNode(Opcodes.POP));
        method.instructions.insert(code);
        method.maxStack = Math.max(method.maxStack, 2);
    }

    private static void replaceRegistry(MethodNode initializer, String fieldName, String valueClass,
                                        String projection, String factoryName, boolean filtered) {
        FieldInsnNode assignment = null;
        for (AbstractInsnNode instruction : initializer.instructions) {
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTSTATIC
                    && field.owner.equals(REGISTRY) && field.name.equals(fieldName) && field.desc.equals("L" + REGISTRY + ";")) {
                if (assignment != null) throw new IllegalStateException("Duplicate Paper Registry." + fieldName + " assignment");
                assignment = field;
            }
        }
        if (assignment == null) throw new IllegalStateException("Missing Paper Registry." + fieldName + " assignment");
        AbstractInsnNode constructor = previousInstruction(assignment);
        AbstractInsnNode predicate = filtered ? previousInstruction(constructor) : null;
        AbstractInsnNode entityClass = previousInstruction(filtered ? predicate : constructor);
        AbstractInsnNode duplicate = previousInstruction(entityClass);
        AbstractInsnNode allocation = previousInstruction(duplicate);
        if (!(constructor instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL
                || !call.owner.equals(SIMPLE_REGISTRY) || !call.name.equals("<init>")
                || !call.desc.equals(filtered ? "(Ljava/lang/Class;Ljava/util/function/Predicate;)V" : "(Ljava/lang/Class;)V")
                || filtered && (!(predicate instanceof InvokeDynamicInsnNode factory) || !factory.desc.equals("()Ljava/util/function/Predicate;"))
                || !(entityClass instanceof LdcInsnNode literal) || !Type.getObjectType(valueClass).equals(literal.cst)
                || duplicate == null || duplicate.getOpcode() != Opcodes.DUP
                || !(allocation instanceof TypeInsnNode creation) || creation.getOpcode() != Opcodes.NEW
                || !creation.desc.equals(SIMPLE_REGISTRY)) {
            throw new IllegalStateException("Unsupported Paper Registry." + fieldName + " initializer layout");
        }
        initializer.instructions.insertBefore(allocation,
                new MethodInsnNode(Opcodes.INVOKESTATIC, projection, factoryName, "()L" + REGISTRY + ";", false));
        initializer.instructions.remove(allocation);
        initializer.instructions.remove(duplicate);
        initializer.instructions.remove(entityClass);
        if (predicate != null) initializer.instructions.remove(predicate);
        initializer.instructions.remove(constructor);
    }

    private static AbstractInsnNode previousInstruction(AbstractInsnNode instruction) {
        AbstractInsnNode previous = instruction == null ? null : instruction.getPrevious();
        while (previous != null && previous.getOpcode() < 0) previous = previous.getPrevious();
        return previous;
    }
}
