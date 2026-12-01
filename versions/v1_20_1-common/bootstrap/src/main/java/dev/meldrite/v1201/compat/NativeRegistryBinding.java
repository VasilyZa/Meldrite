package dev.meldrite.v1201.compat;

import dev.meldrite.paper.registry.RegistryProjection;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import org.bukkit.Registry;
import org.bukkit.craftbukkit.v1_20_R1.CraftGameEvent;
import org.bukkit.craftbukkit.v1_20_R1.CraftMusicInstrument;
import org.bukkit.craftbukkit.v1_20_R1.CraftRegistry;
import org.bukkit.craftbukkit.v1_20_R1.generator.structure.CraftStructure;
import org.bukkit.craftbukkit.v1_20_R1.generator.structure.CraftStructureType;
import org.bukkit.craftbukkit.v1_20_R1.inventory.trim.CraftTrimMaterial;
import org.bukkit.craftbukkit.v1_20_R1.inventory.trim.CraftTrimPattern;

public final class NativeRegistryBinding {
    private NativeRegistryBinding() { }
    public static void bind(MinecraftServer server) {
        Map<Class<?>, Registry<?>> projections = new java.util.concurrent.ConcurrentHashMap<>();
        RegistryProjection.bind(type -> projections.computeIfAbsent(type, key -> create(server, key)));
    }
    private static Registry<?> create(MinecraftServer server, Class<?> type) {
        if (type == org.bukkit.entity.EntityType.class) return Registry.ENTITY_TYPE;
        if (type == org.bukkit.Sound.class) return Registry.SOUNDS;
        if (type == org.bukkit.attribute.Attribute.class) return Registry.ATTRIBUTE;
        if (type == org.bukkit.Art.class) return Registry.ART;
        if (type == org.bukkit.block.Biome.class) return Registry.BIOME;
        if (type == org.bukkit.Statistic.class) return Registry.STATISTIC;
        if (type == org.bukkit.entity.Villager.Profession.class) return Registry.VILLAGER_PROFESSION;
        if (type == org.bukkit.entity.Villager.Type.class) return Registry.VILLAGER_TYPE;
        if (type == org.bukkit.entity.Cat.Type.class) return NativeRegistryEnumProjection.createCatVariantRegistry();
        if (type == org.bukkit.entity.Frog.Variant.class) return Registry.FROG_VARIANT;
        if (type == org.bukkit.GameEvent.class) return new CraftRegistry<>(BuiltInRegistries.GAME_EVENT, CraftGameEvent::new);
        if (type == org.bukkit.MusicInstrument.class) return new CraftRegistry<>(() -> server.registryAccess().registryOrThrow(Registries.INSTRUMENT), CraftMusicInstrument::new);
        if (type == org.bukkit.generator.structure.Structure.class) return new CraftRegistry<>(() -> server.registryAccess().registryOrThrow(Registries.STRUCTURE), CraftStructure::new);
        if (type == org.bukkit.generator.structure.StructureType.class) return new CraftRegistry<>(BuiltInRegistries.STRUCTURE_TYPE, CraftStructureType::new);
        if (type == org.bukkit.inventory.meta.trim.TrimMaterial.class) return new CraftRegistry<>(() -> server.registryAccess().registryOrThrow(Registries.TRIM_MATERIAL), CraftTrimMaterial::new);
        if (type == org.bukkit.inventory.meta.trim.TrimPattern.class) return new CraftRegistry<>(() -> server.registryAccess().registryOrThrow(Registries.TRIM_PATTERN), CraftTrimPattern::new);
        if (type == org.bukkit.potion.PotionEffectType.class) return dev.meldrite.paper.registry.PotionEffectProjection.registry();
        if (type == org.bukkit.enchantments.Enchantment.class) return NativeEnchantmentProjection.registry();
        return null;
    }
}
