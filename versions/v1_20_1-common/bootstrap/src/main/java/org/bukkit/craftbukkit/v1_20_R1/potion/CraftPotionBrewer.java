package org.bukkit.craftbukkit.v1_20_R1.potion;

import java.util.Collection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.bukkit.NamespacedKey;
import org.bukkit.potion.PotionData;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

public class CraftPotionBrewer implements org.bukkit.potion.PotionBrewer {
    @Override public Collection<PotionEffect> getEffects(PotionType type, boolean upgraded, boolean extended) {
        return BuiltInRegistries.POTION.get(new ResourceLocation(CraftPotionUtil.fromBukkit(new PotionData(type, extended, upgraded))))
                .getEffects().stream().map(CraftPotionUtil::toBukkit).toList();
    }
    @Override public Collection<PotionEffect> getEffectsFromDamage(int damage) {
        var old = new net.minecraft.nbt.CompoundTag();
        old.putInt("id", 373); old.putShort("Damage", (short) damage); old.putByte("Count", (byte) 1);
        // ItemPotionFix only upgrades potion damage when the tag field exists.
        old.put("tag", new net.minecraft.nbt.CompoundTag());
        var fixed = net.minecraft.util.datafix.DataFixers.getDataFixer().update(net.minecraft.util.datafix.fixes.References.ITEM_STACK,
                new com.mojang.serialization.Dynamic<net.minecraft.nbt.Tag>(net.minecraft.nbt.NbtOps.INSTANCE, old), -1,
                net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        var stack = dev.meldrite.v1201.compat.NativeItemBridge.readNativeStack((net.minecraft.nbt.CompoundTag) fixed.getValue());
        return net.minecraft.world.item.alchemy.PotionUtils.getMobEffects(stack).stream().map(CraftPotionUtil::toBukkit).toList();
    }
    @Override public PotionEffect createEffect(PotionEffectType type, int duration, int amplifier) {
        java.util.Objects.requireNonNull(type); return new PotionEffect(type, type.isInstant() ? 1 : (int) (duration * type.getDurationModifier()), amplifier);
    }
    @Override public void addPotionMix(io.papermc.paper.potion.PotionMix mix) { dev.meldrite.v1201.compat.NativeBrewing.add(mix); }
    @Override public void removePotionMix(NamespacedKey key) { dev.meldrite.v1201.compat.NativeBrewing.remove(key); }
    @Override public void resetPotionMixes() { dev.meldrite.v1201.compat.NativeBrewing.reset(); }
}
