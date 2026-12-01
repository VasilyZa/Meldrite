package org.bukkit.craftbukkit;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import org.bukkit.Particle;

/** Legacy package entry point retained for plugins compiled against CraftBukkit. */
public final class CraftParticle {
    private CraftParticle() {}

    public static ParticleOptions toNMS(Particle particle) {
        return org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toNMS(particle);
    }

    public static <T> ParticleOptions toNMS(Particle particle, T data) {
        return org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toNMS(particle, data);
    }

    public static Particle toBukkit(ParticleOptions effect) {
        return org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toBukkit(effect);
    }

    public static Particle toBukkit(ParticleType<?> type) {
        return org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toBukkit(type);
    }
}
