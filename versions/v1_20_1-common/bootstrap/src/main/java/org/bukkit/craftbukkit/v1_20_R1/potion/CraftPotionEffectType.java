package org.bukkit.craftbukkit.v1_20_R1.potion;

import dev.meldrite.paper.compat.PackedRgb;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import org.bukkit.Color;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.craftbukkit.v1_20_R1.attribute.CraftAttributeInstance;
import org.bukkit.craftbukkit.v1_20_R1.attribute.CraftAttributeMap;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.potion.PotionEffectType;

public class CraftPotionEffectType extends PotionEffectType {
    private final MobEffect handle;
    public CraftPotionEffectType(MobEffect handle) { super(BuiltInRegistries.MOB_EFFECT.getId(handle), CraftNamespacedKey.fromMinecraft(BuiltInRegistries.MOB_EFFECT.getKey(handle))); this.handle = java.util.Objects.requireNonNull(handle); }
    public MobEffect getHandle() { return handle; }
    @Override public String getName() {
        var projected = PotionEffectType.getByKey(getKey());
        return projected != null && projected != this ? projected.getName() : "UNKNOWN_EFFECT_TYPE_" + getId();
    }
    @Override public double getDurationModifier() { return 1; }
    @Override public boolean isInstant() { return handle.isInstantenous(); }
    @Override public Color getColor() { return PackedRgb.toBukkit(handle.getColor()); }
    @Override public String translationKey() { return handle.getDescriptionId(); }
    @Override public Category getEffectCategory() { return fromNMS(handle.getCategory()); }
    public static Category fromNMS(MobEffectCategory category) { return Category.valueOf(java.util.Objects.requireNonNull(category).name()); }
    @Override public Map<Attribute, AttributeModifier> getEffectAttributes() {
        var result = new java.util.HashMap<Attribute, AttributeModifier>();
        handle.getAttributeModifiers().forEach((attribute, modifier) -> {
            var projected = CraftAttributeMap.fromMinecraft(BuiltInRegistries.ATTRIBUTE.getKey(attribute).toString());
            if (projected == null) throw new IllegalArgumentException("Unprojected effect attribute: " + BuiltInRegistries.ATTRIBUTE.getKey(attribute));
            result.put(projected, CraftAttributeInstance.convert(modifier));
        });
        return Map.copyOf(result);
    }
    @Override public double getAttributeModifierAmount(Attribute attribute, int amplifier) {
        if (amplifier < 0) throw new IllegalArgumentException("Negative amplifier");
        var modifier = handle.getAttributeModifiers().get(CraftAttributeMap.toMinecraft(attribute));
        if (modifier == null) throw new IllegalArgumentException("Attribute is absent from effect");
        return handle.getAttributeModifierValue(amplifier, modifier);
    }
}
