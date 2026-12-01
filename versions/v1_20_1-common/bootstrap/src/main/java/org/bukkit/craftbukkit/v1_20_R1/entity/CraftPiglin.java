package org.bukkit.craftbukkit.v1_20_R1.entity;
import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativePiglinItems;
import dev.meldrite.v1201.hook.PiglinEntityPaperAccessMixin;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.piglin.Piglin;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers;
public class CraftPiglin extends CraftPiglinAbstract implements org.bukkit.entity.Piglin, com.destroystokyo.paper.entity.CraftRangedEntity<Piglin> {
    public CraftPiglin(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Piglin getHandle() { return (Piglin) super.getHandle(); }
    private NativePiglinItems items() { return (NativePiglinItems) getHandle(); }
    private PiglinEntityPaperAccessMixin access() { return (PiglinEntityPaperAccessMixin) getHandle(); }
    @Override public boolean isAbleToHunt() { return access().meldrite$cannotHunt(); }
    @Override public void setIsAbleToHunt(boolean value) { requireWritable(); access().meldrite$cannotHunt(value); }
    private net.minecraft.world.item.Item item(Material material) { var item = CraftMagicNumbers.getItem(java.util.Objects.requireNonNull(material, "material")); if (item == null) throw new IllegalArgumentException("Material must be an item"); return item; }
    @Override public boolean addBarterMaterial(Material material) { var item = item(material); requireWritable(); return items().meldrite$barterItems().add(item); }
    @Override public boolean removeBarterMaterial(Material material) { var item = item(material); requireWritable(); return items().meldrite$barterItems().remove(item); }
    @Override public boolean addMaterialOfInterest(Material material) { var item = item(material); requireWritable(); return items().meldrite$interestItems().add(item); }
    @Override public boolean removeMaterialOfInterest(Material material) { var item = item(material); requireWritable(); return items().meldrite$interestItems().remove(item); }
    @Override public java.util.Set<Material> getInterestList() { return items().meldrite$interestItems().stream().map(CraftMagicNumbers::getMaterial).collect(java.util.stream.Collectors.toUnmodifiableSet()); }
    @Override public java.util.Set<Material> getBarterList() { return items().meldrite$barterItems().stream().map(CraftMagicNumbers::getMaterial).collect(java.util.stream.Collectors.toUnmodifiableSet()); }
    @Override public org.bukkit.inventory.Inventory getInventory() { return new CraftInventory(getHandle().getInventory(), this); }
    @Override public void setChargingCrossbow(boolean value) { requireWritable(); getHandle().setChargingCrossbow(value); }
    @Override public boolean isChargingCrossbow() { return access().meldrite$isCharging(); }
    @Override public void setDancing(boolean value) { requireWritable(); var brain = getHandle().getBrain(); if (value) { brain.setMemory(MemoryModuleType.DANCING, true); brain.setMemory(MemoryModuleType.CELEBRATE_LOCATION, getHandle().getOnPosLegacy()); } else { brain.eraseMemory(MemoryModuleType.DANCING); brain.eraseMemory(MemoryModuleType.CELEBRATE_LOCATION); } }
    @Override public void setDancing(long duration) { requireWritable(); getHandle().getBrain().setMemoryWithExpiry(MemoryModuleType.DANCING, true, duration); getHandle().getBrain().setMemoryWithExpiry(MemoryModuleType.CELEBRATE_LOCATION, getHandle().getOnPosLegacy(), duration); }
    @Override public boolean isDancing() { return getHandle().isDancing(); }
}
