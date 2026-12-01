package org.bukkit.craftbukkit.v1_20_R1.attribute;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity;

public final class CraftAttributeInstance implements org.bukkit.attribute.AttributeInstance {
    private final CraftLivingEntity owner;
    private final Attribute attribute;
    private final net.minecraft.world.entity.ai.attributes.AttributeInstance handle;
    public CraftAttributeInstance(CraftLivingEntity owner, Attribute attribute, net.minecraft.world.entity.ai.attributes.AttributeInstance handle) { this.owner = owner; this.attribute = attribute; this.handle = handle; }
    public CraftAttributeInstance(net.minecraft.world.entity.ai.attributes.AttributeInstance handle, Attribute attribute) { this(null, java.util.Objects.requireNonNull(attribute), java.util.Objects.requireNonNull(handle)); }
    public net.minecraft.world.entity.ai.attributes.AttributeInstance getHandle() { if (owner != null) owner.getHandle(); return handle; }
    private void writable() { if (owner != null) owner.requireWritable(); else dev.meldrite.v1201.compat.NativeRecipes.requireThread(); }
    public static AttributeModifier convert(net.minecraft.world.entity.ai.attributes.AttributeModifier modifier) { return new AttributeModifier(modifier.getId(), modifier.getName(), modifier.getAmount(), AttributeModifier.Operation.values()[modifier.getOperation().ordinal()]); }
    public static net.minecraft.world.entity.ai.attributes.AttributeModifier convert(AttributeModifier modifier) { return nativeModifier(modifier); }
    @Override public Attribute getAttribute() { return attribute; }
    @Override public double getBaseValue() { return getHandle().getBaseValue(); }
    @Override public void setBaseValue(double value) { if (!Double.isFinite(value)) throw new IllegalArgumentException("nonfinite attribute value"); writable(); getHandle().setBaseValue(value); }
    @Override public java.util.Collection<AttributeModifier> getModifiers() { return getHandle().getModifiers().stream().map(modifier -> new AttributeModifier(modifier.getId(), modifier.getName(), modifier.getAmount(), AttributeModifier.Operation.values()[modifier.getOperation().ordinal()])).toList(); }
    private static net.minecraft.world.entity.ai.attributes.AttributeModifier nativeModifier(AttributeModifier modifier) { java.util.Objects.requireNonNull(modifier); return new net.minecraft.world.entity.ai.attributes.AttributeModifier(modifier.getUniqueId(), modifier.getName(), modifier.getAmount(), net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.values()[modifier.getOperation().ordinal()]); }
    @Override public void addModifier(AttributeModifier modifier) { writable(); getHandle().addPermanentModifier(nativeModifier(modifier)); }
    @Override public void addTransientModifier(AttributeModifier modifier) { writable(); getHandle().addTransientModifier(nativeModifier(modifier)); }
    @Override public void removeModifier(AttributeModifier modifier) { writable(); getHandle().removeModifier(java.util.Objects.requireNonNull(modifier).getUniqueId()); }
    @Override public double getValue() { return getHandle().getValue(); }
    @Override public double getDefaultValue() { return getHandle().getAttribute().getDefaultValue(); }
}
