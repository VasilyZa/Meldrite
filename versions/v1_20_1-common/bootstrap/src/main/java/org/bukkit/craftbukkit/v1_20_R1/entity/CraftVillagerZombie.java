package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativeVillagerConversionState;
import dev.meldrite.v1201.hook.ZombieVillagerEntityPaperAccessMixin;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.ZombieVillager;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Villager;

public class CraftVillagerZombie extends CraftZombie implements org.bukkit.entity.ZombieVillager {
    public CraftVillagerZombie(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public ZombieVillager getHandle() { return (ZombieVillager) super.getHandle(); }
    private ZombieVillagerEntityPaperAccessMixin conversion() { return (ZombieVillagerEntityPaperAccessMixin) getHandle(); }
    @Override public Villager.Profession getVillagerProfession() { return CraftVillager.nmsToBukkitProfession(getHandle().getVillagerData().getProfession()); }
    @Override public void setVillagerProfession(Villager.Profession profession) { var nativeProfession = CraftVillager.bukkitToNmsProfession(profession); requireWritable(); getHandle().setVillagerData(getHandle().getVillagerData().setProfession(nativeProfession)); }
    @Override public Villager.Type getVillagerType() { return CraftVillager.nmsToBukkitType(getHandle().getVillagerData().getType()); }
    @Override public void setVillagerType(Villager.Type type) { var nativeType = CraftVillager.bukkitToNmsType(type); requireWritable(); getHandle().setVillagerData(getHandle().getVillagerData().setType(nativeType)); }
    @Override public boolean isConverting() { return getHandle().isConverting(); }
    @Override public int getConversionTime() { if (!isConverting()) throw new IllegalStateException("Entity is not converting"); return conversion().meldrite$getConversionTimer(); }
    @Override public void setConversionTime(int ticks) { setConversionTime(ticks, true); }
    @Override public void setConversionTime(int ticks, boolean broadcast) {
        requireWritable();
        if (ticks < 0) { conversion().meldrite$setConversionTimer(-1); getHandle().getEntityData().set(ZombieVillagerEntityPaperAccessMixin.meldrite$converting(), false); conversion().meldrite$setConverter(null); getHandle().removeEffect(MobEffects.DAMAGE_BOOST); return; }
        var state = (NativeVillagerConversionState) getHandle();
        state.meldrite$setBroadcastConversion(broadcast);
        try { conversion().meldrite$startConversion(null, ticks); } finally { state.meldrite$setBroadcastConversion(true); }
    }
    @Override public OfflinePlayer getConversionPlayer() { var uuid = conversion().meldrite$getConverter(); return uuid == null ? null : getServer().getOfflinePlayer(uuid); }
    @Override public void setConversionPlayer(OfflinePlayer player) { requireWritable(); if (isConverting()) conversion().meldrite$setConverter(player == null ? null : player.getUniqueId()); }
}
