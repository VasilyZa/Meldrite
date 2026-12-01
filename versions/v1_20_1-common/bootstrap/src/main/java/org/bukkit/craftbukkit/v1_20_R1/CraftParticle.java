package org.bukkit.craftbukkit.v1_20_R1;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.EntityPositionSource;
import net.minecraft.world.level.gameevent.PositionSource;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Vibration;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.inventory.ItemStack;
import org.joml.Vector3f;

/** Maps the Bukkit 1.20.1 particle API to native particle effects. */
public final class CraftParticle {
    private static final Map<String, String> LEGACY_KEYS = Map.ofEntries(
            Map.entry("EXPLOSION_NORMAL", "poof"), Map.entry("EXPLOSION_LARGE", "explosion"),
            Map.entry("EXPLOSION_HUGE", "explosion_emitter"), Map.entry("FIREWORKS_SPARK", "firework"),
            Map.entry("WATER_BUBBLE", "bubble"), Map.entry("WATER_SPLASH", "splash"),
            Map.entry("WATER_WAKE", "fishing"), Map.entry("SUSPENDED", "underwater"),
            Map.entry("SUSPENDED_DEPTH", "underwater"), Map.entry("CRIT_MAGIC", "enchanted_hit"),
            Map.entry("SMOKE_NORMAL", "smoke"), Map.entry("SMOKE_LARGE", "large_smoke"),
            Map.entry("SPELL", "effect"), Map.entry("SPELL_INSTANT", "instant_effect"),
            Map.entry("SPELL_MOB", "entity_effect"), Map.entry("SPELL_MOB_AMBIENT", "ambient_entity_effect"),
            Map.entry("SPELL_WITCH", "witch"), Map.entry("DRIP_WATER", "dripping_water"),
            Map.entry("DRIP_LAVA", "dripping_lava"), Map.entry("VILLAGER_ANGRY", "angry_villager"),
            Map.entry("VILLAGER_HAPPY", "happy_villager"), Map.entry("TOWN_AURA", "mycelium"),
            Map.entry("ENCHANTMENT_TABLE", "enchant"), Map.entry("REDSTONE", "dust"),
            Map.entry("SNOWBALL", "item_snowball"), Map.entry("SNOW_SHOVEL", "item_snowball"),
            Map.entry("SLIME", "item_slime"), Map.entry("ITEM_CRACK", "item"),
            Map.entry("BLOCK_CRACK", "block"), Map.entry("BLOCK_DUST", "block"),
            Map.entry("WATER_DROP", "rain"), Map.entry("MOB_APPEARANCE", "elder_guardian"),
            Map.entry("TOTEM", "totem_of_undying"), Map.entry("FALLING_DUST", "falling_dust"),
            Map.entry("LEGACY_BLOCK_CRACK", "block"), Map.entry("LEGACY_BLOCK_DUST", "block"),
            Map.entry("LEGACY_FALLING_DUST", "falling_dust"));

    private CraftParticle() {}

    public static ParticleOptions toNMS(Particle particle) { return toNMS(particle, null); }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T> ParticleOptions toNMS(Particle particle, T data) {
        String key = LEGACY_KEYS.getOrDefault(particle.name(), particle.name().toLowerCase(java.util.Locale.ROOT));
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.tryBuild("minecraft", key));
        if (type == null) throw new IllegalArgumentException("No native particle for " + particle);
        Class<?> dataType = particle.getDataType();
        if (dataType == Void.class) return (SimpleParticleType) type;
        if (data == null) throw new IllegalArgumentException("Particle " + particle + " requires " + dataType.getName());
        if (dataType == ItemStack.class) return new ItemParticleOption((ParticleType) type, CraftItemStack.asNMSCopy((ItemStack) data));
        if (dataType == BlockData.class) return new BlockParticleOption((ParticleType) type, ((CraftBlockData) data).getState());
        if (dataType == Particle.DustOptions.class) {
            Particle.DustOptions dust = (Particle.DustOptions) data;
            return new DustParticleOptions(color(dust.getColor()), dust.getSize());
        }
        if (dataType == Particle.DustTransition.class) {
            Particle.DustTransition dust = (Particle.DustTransition) data;
            return new DustColorTransitionOptions(color(dust.getColor()), color(dust.getToColor()), dust.getSize());
        }
        if (dataType == Vibration.class) {
            Vibration vibration = (Vibration) data;
            PositionSource source;
            if (vibration.getDestination() instanceof Vibration.Destination.BlockDestination destination) {
                Location location = destination.getLocation();
                source = new BlockPositionSource(new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()));
            } else if (vibration.getDestination() instanceof Vibration.Destination.EntityDestination destination) {
                Entity entity = ((CraftEntity) destination.getEntity()).getHandle();
                source = new EntityPositionSource(entity, entity.getEyeHeight());
            } else {
                throw new IllegalArgumentException("Unsupported vibration destination: " + vibration.getDestination());
            }
            return new VibrationParticleOption(source, vibration.getArrivalTime());
        }
        if (dataType == Float.class) return new SculkChargeParticleOptions((Float) data);
        if (dataType == Integer.class) return new ShriekParticleOption((Integer) data);
        throw new IllegalArgumentException("Unsupported particle data type " + dataType.getName());
    }

    public static Particle toBukkit(ParticleOptions effect) { return toBukkit(effect.getType()); }

    public static Particle toBukkit(ParticleType<?> type) {
        ResourceLocation key = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
        if (key == null) return null;
        String nativeKey = key.getPath();
        for (Map.Entry<String, String> alias : LEGACY_KEYS.entrySet()) {
            if (alias.getValue().equals(nativeKey)) {
                try { return Particle.valueOf(alias.getKey()); } catch (IllegalArgumentException ignored) { }
            }
        }
        try { return Particle.valueOf(nativeKey.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private static Vector3f color(org.bukkit.Color color) {
        return new Vector3f(color.getRed() / 255.0f, color.getGreen() / 255.0f, color.getBlue() / 255.0f);
    }
}
