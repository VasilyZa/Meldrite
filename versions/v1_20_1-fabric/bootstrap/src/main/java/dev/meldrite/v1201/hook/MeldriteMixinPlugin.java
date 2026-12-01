package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.bootstrap.NativeRuntimeMappings;
import dev.meldrite.v1201.compat.NativeLegacyNmsApiTransform;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Adds compatibility members directly to the real game class before plugin reflection sees it. */
public final class MeldriteMixinPlugin implements IMixinConfigPlugin {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("Meldrite");

    @Override
    public void onLoad(String mixinPackage) {
        dev.meldrite.bootstrap.StartupBanner.print(FabricLoader.getInstance()
                .getModContainer("meldrite").orElseThrow().getMetadata().getVersion().getFriendlyString(), LOGGER::info);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("StateAccess") || mixinClassName.endsWith("Accessor")
                || mixinClassName.endsWith("StateAccessor")) return false;
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith("PlayerListOrderApiMixin")) {
            dev.meldrite.v1201.compat.NativePlayerListApiTransform.apply(targetClass);
            return;
        }
        if (mixinClassName.endsWith("NativeMaterialMixin")) {
            dev.meldrite.v1201.compat.NativeMaterialApiTransform.apply(targetClass);
            return;
        }
        if (mixinClassName.endsWith(".NativeEntityTypeMixin")
                || mixinClassName.endsWith(".NativeAttributeMixin")
                || mixinClassName.endsWith(".NativeVillagerProfessionMixin")
                || mixinClassName.endsWith(".NativeBiomeMixin")
                || mixinClassName.endsWith(".NativeEnchantmentTargetMixin")
                || mixinClassName.endsWith(".NativeItemRarityMixin")
                || mixinClassName.endsWith(".NativeCreativeCategoryMixin")
                || mixinClassName.endsWith(".NativeEntityTypeRegistryMixin")) {
            dev.meldrite.v1201.compat.NativeRegistryApiTransform.apply(targetClass);
            return;
        }
        if (NativeLegacyNmsApiTransform.apply(targetClass, mixinClassName, NativeRuntimeMappings::current)) {
            return;
        }
        if (mixinClassName.endsWith("BrewingCustomRecipesMixin")) {
            MappingResolver mappings = FabricLoader.getInstance().getMappingResolver();
            String stack = "L" + mappings.mapClassName("intermediary", "net.minecraft.class_1799").replace('.', '/') + ";";
            addBrewingMember(targetClass, "isCustomIngredient", "(" + stack + ")Z", "ingredient");
            addBrewingMember(targetClass, "isCustomInput", "(" + stack + ")Z", "input");
            addBrewingMember(targetClass, "addPotionMix", "(Lio/papermc/paper/potion/PotionMix;)V", "add");
            addBrewingMember(targetClass, "removePotionMix", "(Lorg/bukkit/NamespacedKey;)Z", "remove");
            addBrewingMember(targetClass, "reload", "()V", "reset");
            return;
        }
    }

    private static void addBrewingMember(ClassNode targetClass, String name, String descriptor, String targetMethod) {
        if (targetClass.methods.stream().anyMatch(method -> name.equals(method.name) && descriptor.equals(method.desc))) return;
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, descriptor, null, null);
        if (org.objectweb.asm.Type.getArgumentTypes(descriptor).length > 0) method.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "dev/meldrite/v1201/compat/NativeBrewing", targetMethod, descriptor, false));
        method.instructions.add(new InsnNode(org.objectweb.asm.Type.getReturnType(descriptor).getOpcode(Opcodes.IRETURN)));
        targetClass.methods.add(method);
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
