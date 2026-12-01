package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeRegistryEnumProjection;
import dev.meldrite.v1201.hook.MerchantEntityPaperAccessMixin;
import dev.meldrite.v1201.hook.VillagerEntityPaperAccessMixin;
import dev.meldrite.v1201.hook.VillagerGossipsPaperAccessMixin;
import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.VillagerType;
import org.bukkit.Location;
import org.bukkit.entity.Villager;

public class CraftVillager extends CraftAbstractVillager implements Villager {
    public CraftVillager(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public net.minecraft.world.entity.npc.Villager getHandle() { return (net.minecraft.world.entity.npc.Villager) super.getHandle(); }
    private VillagerEntityPaperAccessMixin access() { return (VillagerEntityPaperAccessMixin) getHandle(); }
    @Override public void remove() {
        if (isRemovedOnServerThread()) return;
        requireWritable();
        access().meldrite$releaseAllTickets();
        super.remove();
    }
    public static Profession nmsToBukkitProfession(VillagerProfession profession) { return NativeRegistryEnumProjection.profession(profession); }
    public static VillagerProfession bukkitToNmsProfession(Profession profession) { return NativeRegistryEnumProjection.profession(profession); }
    public static Type nmsToBukkitType(VillagerType type) { return NativeRegistryEnumProjection.villagerType(type); }
    public static VillagerType bukkitToNmsType(Type type) { return NativeRegistryEnumProjection.villagerType(type); }
    @Override public Profession getProfession() { return nmsToBukkitProfession(getHandle().getVillagerData().getProfession()); }
    @Override public void setProfession(Profession profession) { var nativeProfession = bukkitToNmsProfession(profession); requireWritable(); getHandle().setVillagerData(getHandle().getVillagerData().setProfession(nativeProfession)); }
    @Override public Type getVillagerType() { return nmsToBukkitType(getHandle().getVillagerData().getType()); }
    @Override public void setVillagerType(Type type) { var nativeType = bukkitToNmsType(type); requireWritable(); getHandle().setVillagerData(getHandle().getVillagerData().setType(nativeType)); }
    @Override public int getVillagerLevel() { return getHandle().getVillagerData().getLevel(); }
    @Override public void setVillagerLevel(int level) { if (level < 1 || level > 5) throw new IllegalArgumentException("Villager level must be between 1 and 5"); requireWritable(); getHandle().setVillagerData(getHandle().getVillagerData().setLevel(level)); }
    @Override public int getVillagerExperience() { return getHandle().getVillagerXp(); }
    @Override public void setVillagerExperience(int experience) { if (experience < 0) throw new IllegalArgumentException("Experience must be nonnegative"); requireWritable(); getHandle().setVillagerXp(experience); }
    @Override public boolean increaseLevel(int amount) {
        if (amount <= 0 || amount > 5 - getVillagerLevel()) throw new IllegalArgumentException("Final villager level must be between 1 and 5");
        requireWritable(); var trades = VillagerTrades.TRADES.get(getHandle().getVillagerData().getProfession());
        if (trades == null || trades.isEmpty()) { setVillagerLevel(getVillagerLevel() + amount); return false; }
        for (int i = 0; i < amount; i++) access().meldrite$levelUp();
        return true;
    }
    @Override public boolean addTrades(int amount) {
        if (amount <= 0) throw new IllegalArgumentException("Trade count must be positive"); requireWritable();
        var trades = VillagerTrades.TRADES.get(getHandle().getVillagerData().getProfession());
        if (trades == null || trades.isEmpty()) return false;
        var pool = trades.get(getVillagerLevel()); if (pool == null) return false;
        ((MerchantEntityPaperAccessMixin) getHandle()).meldrite$fillOffers(getHandle().getOffers(), pool, amount); return true;
    }
    @Override public int getRestocksToday() { return access().meldrite$getRestocksToday(); }
    @Override public void setRestocksToday(int restocks) { requireWritable(); access().meldrite$setRestocksToday(restocks); }
    @Override public boolean sleep(Location location) {
        java.util.Objects.requireNonNull(location, "location"); if (!getWorld().equals(location.getWorld())) throw new IllegalArgumentException("Cannot sleep across worlds");
        requireWritable(); var pos = new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        if (!(getHandle().level().getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.BedBlock)) return false;
        getHandle().startSleeping(pos); return true;
    }
    @Override public void wakeup() { if (!isSleeping()) throw new IllegalStateException("Villager is not sleeping"); requireWritable(); getHandle().stopSleeping(); }
    @Override public void shakeHead() { requireWritable(); access().meldrite$shakeHead(); }
    @Override public org.bukkit.entity.ZombieVillager zombify() {
        requireWritable(); var original = getHandle(); var world = (net.minecraft.server.level.ServerLevel) original.level(); var silent = original.isSilent();
        var zombie = dev.meldrite.v1201.compat.NativeMobConversionEvents.convert(original, net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER, false, org.bukkit.event.entity.EntityTransformEvent.TransformReason.INFECTION, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM); if (zombie == null) return null;
        dev.meldrite.v1201.compat.NativeMobInitialization.finalizeSpawn(zombie, world,
                world.getCurrentDifficultyAt(zombie.blockPosition()), net.minecraft.world.entity.MobSpawnType.CONVERSION,
                new net.minecraft.world.entity.monster.Zombie.ZombieGroupData(false, true), null);
        zombie.setVillagerData(original.getVillagerData()); zombie.setGossips(original.getGossips().store(net.minecraft.nbt.NbtOps.INSTANCE));
        zombie.setTradeOffers(original.getOffers().createTag()); zombie.setVillagerXp(original.getVillagerXp());
        if (!silent) world.levelEvent(null, 1026, original.blockPosition(), 0);
        return (org.bukkit.entity.ZombieVillager) NativeEntityExtensions.bukkit(zombie);
    }
    @Override public Reputation getReputation(UUID uuid) {
        java.util.Objects.requireNonNull(uuid, "uuid"); var values = getHandle().getGossips().getGossipEntries().get(uuid);
        var result = new java.util.EnumMap<ReputationType, Integer>(ReputationType.class);
        if (values != null) values.forEach((type, value) -> result.put(ReputationType.valueOf(type.name()), value)); return new Reputation(result);
    }
    @Override public Map<UUID, Reputation> getReputations() { var result = new java.util.HashMap<UUID, Reputation>(); getHandle().getGossips().getGossipEntries().keySet().forEach(uuid -> result.put(uuid, getReputation(uuid))); return result; }
    @Override public void setReputation(UUID uuid, Reputation reputation) {
        java.util.Objects.requireNonNull(uuid, "uuid"); java.util.Objects.requireNonNull(reputation, "reputation"); requireWritable(); var gossip = getHandle().getGossips();
        for (var type : net.minecraft.world.entity.ai.gossip.GossipType.values()) {
            var apiType = ReputationType.valueOf(type.name()); if (!reputation.hasReputationSet(apiType)) continue;
            int value = reputation.getReputation(apiType);
            var values = gossip.getGossipEntries().get(uuid);
            if (values == null && value != 0) { gossip.add(uuid, type, 2); values = gossip.getGossipEntries().get(uuid); }
            if (values != null) { if (value == 0) values.removeInt(type); else values.put(type, value); }
        }
    }
    @Override public void setReputations(Map<UUID, Reputation> reputations) { reputations.forEach(this::setReputation); }
    @Override public void clearReputations() { requireWritable(); ((VillagerGossipsPaperAccessMixin) getHandle().getGossips()).meldrite$reputations().clear(); }
}
