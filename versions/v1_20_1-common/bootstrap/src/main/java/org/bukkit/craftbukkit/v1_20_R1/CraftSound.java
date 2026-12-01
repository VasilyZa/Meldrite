package org.bukkit.craftbukkit.v1_20_R1;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import org.bukkit.Sound;

public final class CraftSound {
    private CraftSound() {}
    public static SoundEvent getSoundEffect(String name) {
        if (name == null) throw new IllegalArgumentException("sound");
        var key = org.bukkit.NamespacedKey.fromString(name);
        if (key == null) throw new IllegalArgumentException("Invalid sound: " + name);
        var event = BuiltInRegistries.SOUND_EVENT.get(new net.minecraft.resources.ResourceLocation(key.getNamespace(), key.getKey()));
        if (event == null) throw new IllegalArgumentException("Sound does not exist: " + name);
        return event;
    }
    public static SoundEvent getSoundEffect(Sound sound) {
        return getSoundEffect(sound.getKey().toString());
    }
    public static Sound getBukkit(SoundEvent event) {
        if (event == null) return null;
        return dev.meldrite.v1201.compat.NativeRegistryEnumProjection.sound(event);
    }
    public static String getSound(Sound sound) {
        var key = java.util.Objects.requireNonNull(sound, "sound").getKey();
        return org.bukkit.NamespacedKey.MINECRAFT.equals(key.getNamespace()) ? key.getKey() : key.toString();
    }
}
