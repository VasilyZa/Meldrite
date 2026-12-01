package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.hook.RaidPaperAccessMixin;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.Location;
import org.bukkit.Raid;
import org.bukkit.entity.Raider;

public final class CraftRaid implements Raid {
    private final net.minecraft.world.entity.raid.Raid handle;
    public CraftRaid(net.minecraft.world.entity.raid.Raid handle) { this.handle = java.util.Objects.requireNonNull(handle, "handle"); }
    public net.minecraft.world.entity.raid.Raid getHandle() { return handle; }
    private RaidPaperAccessMixin state() { return (RaidPaperAccessMixin) handle; }
    @Override public boolean isStarted() { return handle.isStarted(); }
    @Override public long getActiveTicks() { return state().meldrite$activeTicks(); }
    @Override public int getBadOmenLevel() { return handle.getBadOmenLevel(); }
    @Override public void setBadOmenLevel(int level) {
        if (level < 0 || level > handle.getMaxBadOmenLevel()) throw new IllegalArgumentException("Invalid bad omen level");
        NativeEntityExtensions.requireThread((ServerLevel) handle.getLevel()); handle.setBadOmenLevel(level);
    }
    @Override public Location getLocation() { var pos = handle.getCenter(); return new Location(NativeEntityExtensions.world((ServerLevel) handle.getLevel()), pos.getX(), pos.getY(), pos.getZ()); }
    @Override public RaidStatus getStatus() { return handle.isStopped() ? RaidStatus.STOPPED : handle.isVictory() ? RaidStatus.VICTORY : handle.isLoss() ? RaidStatus.LOSS : RaidStatus.ONGOING; }
    @Override public int getSpawnedGroups() { return handle.getGroupsSpawned(); }
    @Override public int getTotalGroups() { return getTotalWaves() + (getBadOmenLevel() > 1 ? 1 : 0); }
    @Override public int getTotalWaves() { return state().meldrite$waveCount(); }
    @Override public float getTotalHealth() { return handle.getHealthOfLivingRaiders(); }
    @Override public Set<UUID> getHeroes() { return java.util.Collections.unmodifiableSet(state().meldrite$heroes()); }
    @Override public List<Raider> getRaiders() { return handle.getAllRaiders().stream().map(entity -> (Raider) NativeEntityExtensions.bukkit(entity)).toList(); }
}
