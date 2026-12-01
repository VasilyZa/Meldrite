package org.bukkit.craftbukkit.v1_20_R1.advancement;

import java.util.Collection;
import java.util.Date;
import net.minecraft.server.PlayerAdvancements;
import org.bukkit.advancement.Advancement;

public class CraftAdvancementProgress implements org.bukkit.advancement.AdvancementProgress {
    private final CraftAdvancement advancement;
    private final PlayerAdvancements playerData;
    private final net.minecraft.advancements.AdvancementProgress handle;
    public CraftAdvancementProgress(CraftAdvancement advancement, PlayerAdvancements player, net.minecraft.advancements.AdvancementProgress handle) {
        this.advancement = java.util.Objects.requireNonNull(advancement); this.playerData = java.util.Objects.requireNonNull(player); this.handle = java.util.Objects.requireNonNull(handle);
    }
    private void writable() { dev.meldrite.v1201.compat.NativeRecipes.requireThread(); }
    @Override public Advancement getAdvancement() { return advancement; }
    @Override public boolean isDone() { return handle.isDone(); }
    @Override public boolean awardCriteria(String criterion) { writable(); return playerData.award(advancement.getHandle(), java.util.Objects.requireNonNull(criterion)); }
    @Override public boolean revokeCriteria(String criterion) { writable(); return playerData.revoke(advancement.getHandle(), java.util.Objects.requireNonNull(criterion)); }
    @Override public Date getDateAwarded(String criterion) {
        var progress = handle.getCriterion(java.util.Objects.requireNonNull(criterion));
        return progress == null ? null : progress.getObtained();
    }
    private static Collection<String> copy(Iterable<String> criteria) { var result = new java.util.ArrayList<String>(); criteria.forEach(result::add); return java.util.List.copyOf(result); }
    @Override public Collection<String> getRemainingCriteria() { return copy(handle.getRemainingCriteria()); }
    @Override public Collection<String> getAwardedCriteria() { return copy(handle.getCompletedCriteria()); }
}
