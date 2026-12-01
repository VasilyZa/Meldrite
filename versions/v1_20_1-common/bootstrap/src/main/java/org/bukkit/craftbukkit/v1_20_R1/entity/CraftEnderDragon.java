package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativeDragonPhaseProjection;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

public class CraftEnderDragon extends CraftMob implements org.bukkit.entity.EnderDragon, CraftEnemy {
    public CraftEnderDragon(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public EnderDragon getHandle() { return (EnderDragon) super.getHandle(); }
    @Override public org.bukkit.entity.EnderDragon.Phase getPhase() { return getBukkitPhase(getHandle().getPhaseManager().getCurrentPhase().getPhase()); }
    @Override public void setPhase(org.bukkit.entity.EnderDragon.Phase phase) { requireWritable(); getHandle().getPhaseManager().setPhase(getMinecraftPhase(phase)); }
    public static org.bukkit.entity.EnderDragon.Phase getBukkitPhase(net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> phase) { return NativeDragonPhaseProjection.bukkit(phase); }
    public static net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> getMinecraftPhase(org.bukkit.entity.EnderDragon.Phase phase) { return NativeDragonPhaseProjection.nativePhase(phase); }
    @Override public org.bukkit.boss.BossBar getBossBar() { var battle = getDragonBattle(); return battle == null ? null : battle.getBossBar(); }
    @Override public org.bukkit.boss.DragonBattle getDragonBattle() { var fight = getHandle().getDragonFight(); return fight == null ? null : new org.bukkit.craftbukkit.v1_20_R1.boss.CraftDragonBattle(fight); }
    @Override public int getDeathAnimationTicks() { return getHandle().dragonDeathTime; }
    @Override public org.bukkit.Location getPodium() { var p = getHandle().getFightOrigin(); return p == null ? null : new org.bukkit.Location(getWorld(), p.getX(), p.getY(), p.getZ()); }
    @Override public void setPodium(org.bukkit.Location location) { if (location != null && location.getWorld() != getWorld()) throw new IllegalArgumentException("different world"); requireWritable(); getHandle().setFightOrigin(location == null ? null : new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ())); }
    @Override public java.util.Set<org.bukkit.entity.ComplexEntityPart> getParts() { var result = new java.util.LinkedHashSet<org.bukkit.entity.ComplexEntityPart>(); for (var part : getHandle().getSubEntities()) result.add((CraftEnderDragonPart) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(part)); return java.util.Collections.unmodifiableSet(result); }
}
