package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity;
import org.bukkit.event.entity.LingeringPotionSplashEvent;
import org.bukkit.event.entity.PotionSplashEvent;

/** Applies plugin targeting decisions at the existing native potion loop boundaries. */
public final class NativePotionEvents {
    private record Victim(Vec3 position, double intensity) { }
    private static final ThreadLocal<Set<ThrownPotion>> ACTIVE = new ThreadLocal<>();

    public static final class Splash {
        private final ThrownPotion potion;
        private final Level world;
        private final Vec3 position;
        private final Map<LivingEntity, Victim> victims;
        private final List<LivingEntity> entities;

        private Splash(ThrownPotion potion, Map<LivingEntity, Victim> victims, List<LivingEntity> entities) {
            this.potion = potion;
            this.world = potion.level();
            this.position = potion.position();
            this.victims = victims;
            this.entities = entities;
        }

        public List<LivingEntity> entities() { return entities; }

        public boolean current(LivingEntity entity) {
            Victim victim = victims.get(entity);
            return victim != null && !potion.isRemoved() && potion.level() == world
                    && potion.position().equals(position) && !entity.isRemoved() && entity.level() == world
                    && entity.position().equals(victim.position());
        }

        public double intensity(LivingEntity entity) {
            Victim victim = victims.get(entity);
            return victim == null || !current(entity) ? 0 : victim.intensity();
        }
    }

    private NativePotionEvents() { }

    public static boolean requiresEmptySplash(ThrownPotion potion) {
        if (!NativeEntityExtensions.eventsAvailable() || potion.level().isClientSide) return false;
        return potion.getItem().is(Items.LINGERING_POTION)
                ? LingeringPotionSplashEvent.getHandlerList().getRegisteredListeners().length != 0
                : PotionSplashEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    /** A null selection retains the native query and attenuation without additional work. */
    public static Splash splash(ThrownPotion potion, Entity directHit, List<LivingEntity> nearby) {
        if (potion.level().isClientSide || !NativeEntityExtensions.eventsAvailable()
                || PotionSplashEvent.getHandlerList().getRegisteredListeners().length == 0) return null;
        NativeEntityExtensions.requireThread(potion);
        if (potion.isRemoved()) return new Splash(potion, Map.of(), List.of());
        Set<ThrownPotion> active = enter(potion);
        if (active == null) return new Splash(potion, Map.of(), List.of());
        try {
            Level world = potion.level();
            Vec3 position = potion.position();
            var positions = new IdentityHashMap<LivingEntity, Vec3>();
            var affected = new LinkedHashMap<org.bukkit.entity.LivingEntity, Double>();
            for (LivingEntity entity : nearby) {
                double distance = potion.distanceToSqr(entity);
                if (!entity.isRemoved() && entity.level() == world && entity.isAffectedByPotions() && distance < 16) {
                    positions.put(entity, entity.position());
                    double intensity = entity == directHit ? 1 : 1 - Math.sqrt(distance) / 4;
                    affected.put((org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity), intensity);
                }
            }
            var event = new PotionSplashEvent((org.bukkit.entity.ThrownPotion) NativeEntityExtensions.bukkit(potion), affected);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || potion.isRemoved() || potion.level() != world
                    || !potion.position().equals(position)) return new Splash(potion, Map.of(), List.of());
            var victims = new IdentityHashMap<LivingEntity, Victim>();
            var selected = new ArrayList<LivingEntity>();
            for (org.bukkit.entity.LivingEntity facade : event.getAffectedEntities()) {
                if (!(facade instanceof CraftLivingEntity craft)) {
                    throw new IllegalArgumentException("FOREIGN_POTION_TARGET: " + facade.getClass().getName());
                }
                LivingEntity entity = craft.getHandle();
                double intensity = event.getIntensity(facade);
                if (!Double.isFinite(intensity)) throw new IllegalArgumentException("NON_FINITE_POTION_INTENSITY");
                Vec3 before = positions.get(entity);
                if (intensity <= 0 || entity.isRemoved() || entity.level() != world
                        || before != null && !entity.position().equals(before)) continue;
                victims.put(entity, new Victim(entity.position(), Math.min(intensity, 1)));
                selected.add(entity);
            }
            return new Splash(potion, victims, List.copyOf(selected));
        } finally {
            leave(potion, active);
        }
    }

    public static boolean effectAllowed(ThrownPotion potion, LivingEntity target, MobEffect effect, Splash splash) {
        if (splash != null && !splash.current(target)) return false;
        if (!(potion.getOwner() instanceof ServerPlayer owner) || !(target instanceof ServerPlayer)
                || target == owner || owner.getServer().isPvpAllowed()) return true;
        return effect != MobEffects.MOVEMENT_SLOWDOWN && effect != MobEffects.DIG_SLOWDOWN
                && effect != MobEffects.HARM && effect != MobEffects.BLINDNESS && effect != MobEffects.HUNGER
                && effect != MobEffects.WEAKNESS && effect != MobEffects.POISON;
    }

    public static boolean cloud(ThrownPotion potion, AreaEffectCloud cloud) {
        if (potion.level().isClientSide || !NativeEntityExtensions.eventsAvailable()
                || LingeringPotionSplashEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        NativeEntityExtensions.requireThread(potion);
        Set<ThrownPotion> active = enter(potion);
        if (active == null) return false;
        try {
            Level world = potion.level();
            Vec3 position = potion.position();
            var event = new LingeringPotionSplashEvent(
                    (org.bukkit.entity.ThrownPotion) NativeEntityExtensions.bukkit(potion),
                    (org.bukkit.entity.AreaEffectCloud) NativeEntityExtensions.bukkit(cloud));
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || potion.isRemoved() || potion.level() != world
                    || !potion.position().equals(position) || cloud.isRemoved() || cloud.level() != world) {
                cloud.discard();
                return false;
            }
            return true;
        } finally {
            leave(potion, active);
        }
    }

    private static Set<ThrownPotion> enter(ThrownPotion potion) {
        Set<ThrownPotion> active = ACTIVE.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            ACTIVE.set(active);
        }
        return active.add(potion) ? active : null;
    }

    private static void leave(ThrownPotion potion, Set<ThrownPotion> active) {
        active.remove(potion);
        if (active.isEmpty()) ACTIVE.remove();
    }
}
