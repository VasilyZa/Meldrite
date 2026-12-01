package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.warden.AngerManagement;
import net.minecraft.world.entity.monster.warden.Warden;
import org.bukkit.Location;

public final class CraftWarden extends CraftMonster implements org.bukkit.entity.Warden {
    public CraftWarden(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Warden getHandle() { return (Warden) super.getHandle(); }
    private AngerManagement anger() { return getHandle().getAngerManagement(); }
    private Entity nativeEntity(org.bukkit.entity.Entity entity) {
        if (!(entity instanceof CraftEntity craft)) throw new IllegalArgumentException("FOREIGN_ENTITY_FACADE");
        if (craft.getWorld() != getWorld()) throw new IllegalArgumentException("ENTITY_IN_DIFFERENT_WORLD");
        return craft.getHandle();
    }
    @Override public int getAnger() {
        var target = getHandle().getTarget();
        return target == null ? getHighestAnger() : anger().getActiveAnger(target);
    }
    @Override public int getAnger(org.bukkit.entity.Entity entity) { return anger().getActiveAnger(nativeEntity(entity)); }
    @Override public int getHighestAnger() { return getHandle().getClientAngerLevel(); }
    @Override public void increaseAnger(org.bukkit.entity.Entity entity, int increase) {
        if (increase < 0) throw new IllegalArgumentException("increase must be nonnegative");
        requireWritable();
        anger().increaseAnger(nativeEntity(entity), increase);
    }
    @Override public void setAnger(org.bukkit.entity.Entity entity, int value) {
        if (value < 0) throw new IllegalArgumentException("anger must be nonnegative");
        requireWritable();
        Entity target = nativeEntity(entity);
        getHandle().clearAnger(target);
        if (value > 0) anger().increaseAnger(target, value);
    }
    @Override public void clearAnger(org.bukkit.entity.Entity entity) { requireWritable(); getHandle().clearAnger(nativeEntity(entity)); }
    @Override public org.bukkit.entity.LivingEntity getEntityAngryAt() {
        return getHandle().getEntityAngryAt().map(NativeEntityExtensions::bukkit)
                .map(entity -> (org.bukkit.entity.LivingEntity) entity).orElse(null);
    }
    @Override public void setDisturbanceLocation(Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != getWorld()) throw new IllegalArgumentException("location is in a different world");
        requireWritable();
        getHandle().getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.DISTURBANCE_LOCATION,
                new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()));
    }
    @Override public org.bukkit.entity.Warden.AngerLevel getAngerLevel() {
        return switch (getHandle().getAngerLevel()) {
            case CALM -> org.bukkit.entity.Warden.AngerLevel.CALM;
            case AGITATED -> org.bukkit.entity.Warden.AngerLevel.AGITATED;
            case ANGRY -> org.bukkit.entity.Warden.AngerLevel.ANGRY;
        };
    }
}
