package org.bukkit.craftbukkit.v1_20_R1.block;

import java.util.Collection;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.block.Beacon;
import org.bukkit.craftbukkit.v1_20_R1.potion.CraftPotionUtil;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeBeaconRange;
import dev.meldrite.v1201.hook.BeaconBlockEntityAccessMixin;

/** Bukkit beacon state backed by the native 1.20.1 beacon tile. */
public final class CraftBeacon extends CraftBlockEntityState<BeaconBlockEntity> implements Beacon {
    public CraftBeacon(ServerLevel world, BlockPos position, BlockState state, BeaconBlockEntity tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    private BeaconBlockEntityAccessMixin access() { return (BeaconBlockEntityAccessMixin) (Object) snapshot; }
    private NativeBeaconRange rangeAccess() { return (NativeBeaconRange) (Object) snapshot; }

    @Override public Collection<org.bukkit.entity.LivingEntity> getEntitiesInRange() {
        requirePlaced();
        if (!(world.getBlockEntity(position) instanceof BeaconBlockEntity beacon)) return java.util.List.of();
        double radius = ((NativeBeaconRange) beacon).meldrite$getEffectRange();
        var bounds = new net.minecraft.world.phys.AABB(position).inflate(radius).expandTowards(0, world.getHeight(), 0);
        return world.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, bounds, player -> !player.isSpectator()).stream()
                .map(player -> (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(player)).toList();
    }

    @Override public int getTier() { return access().meldrite$level(); }

    @Override public PotionEffect getPrimaryEffect() { return toBukkit(access().meldrite$primary(), access().meldrite$secondary()); }
    @Override public void setPrimaryEffect(PotionEffectType effect) { access().meldrite$primary(toNative(effect)); }
    @Override public PotionEffect getSecondaryEffect() {
        return getTier() >= 4 && access().meldrite$secondary() != access().meldrite$primary()
                ? toBukkit(access().meldrite$secondary(), access().meldrite$primary()) : null;
    }
    @Override public void setSecondaryEffect(PotionEffectType effect) { access().meldrite$secondary(toNative(effect)); }

    private PotionEffect toBukkit(MobEffect effect, MobEffect other) {
        if (effect == null) return null;
        PotionEffectType type = PotionEffectType.getByKey(new org.bukkit.NamespacedKey(
                BuiltInRegistries.MOB_EFFECT.getKey(effect).getNamespace(), BuiltInRegistries.MOB_EFFECT.getKey(effect).getPath()));
        if (type == null) throw new UnsupportedOperationException("UNPROJECTED_BEACON_EFFECT: " + BuiltInRegistries.MOB_EFFECT.getKey(effect));
        int amplifier = getTier() >= 4 && effect == other ? 1 : 0;
        return new PotionEffect(type, (9 + getTier() * 2) * 20, amplifier, true, true, true);
    }

    private static MobEffect toNative(PotionEffectType effect) {
        if (effect == null) return null;
        ResourceLocation id = new ResourceLocation(effect.getKey().getNamespace(), effect.getKey().getKey());
        return BuiltInRegistries.MOB_EFFECT.getOptional(id).orElseThrow(() -> new IllegalArgumentException("Unknown effect: " + effect.getKey()));
    }

    @Override public double getEffectRange() { return rangeAccess().meldrite$getEffectRange(); }
    @Override public void setEffectRange(double range) { rangeAccess().meldrite$setEffectRange(range); }
    @Override public void resetEffectRange() { rangeAccess().meldrite$resetEffectRange(); }

    @Override public Component customName() {
        net.minecraft.network.chat.Component name = snapshot.getCustomName();
        return name == null ? null : GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(name));
    }
    @Override public void customName(Component name) {
        snapshot.setCustomName(name == null ? null : net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(name)));
    }
    @Override public String getCustomName() {
        net.minecraft.network.chat.Component name = snapshot.getCustomName();
        return name == null ? null : CraftChatMessage.fromComponent(name);
    }
    @Override public void setCustomName(String name) { snapshot.setCustomName(CraftChatMessage.fromStringOrNull(name)); }

    @Override public boolean isLocked() { return !getLock().isEmpty(); }
    @Override public String getLock() {
        var nbt = snapshot.saveWithoutMetadata();
        return nbt.contains("Lock") ? nbt.getString("Lock") : "";
    }
    @Override public void setLock(String key) {
        var nbt = snapshot.saveWithoutMetadata();
        if (key == null || key.isEmpty()) nbt.remove("Lock"); else nbt.putString("Lock", key);
        snapshot.load(nbt);
    }
}
