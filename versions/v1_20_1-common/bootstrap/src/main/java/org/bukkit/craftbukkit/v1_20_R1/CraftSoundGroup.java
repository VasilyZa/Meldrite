package org.bukkit.craftbukkit.v1_20_R1;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.SoundType;
import org.bukkit.Sound;
import org.bukkit.SoundGroup;

/** A sound group keeps the native implementation, including custom volume and pitch. */
public final class CraftSoundGroup implements SoundGroup {
    private final SoundType handle;

    public CraftSoundGroup(SoundType handle) { this.handle = java.util.Objects.requireNonNull(handle); }
    public static CraftSoundGroup getSoundGroup(SoundType handle) { return new CraftSoundGroup(handle); }
    public SoundType getHandle() { return handle; }
    @Override public float getVolume() { return handle.getVolume(); }
    @Override public float getPitch() { return handle.getPitch(); }
    @Override public Sound getBreakSound() { return sound(handle.getBreakSound()); }
    @Override public Sound getStepSound() { return sound(handle.getStepSound()); }
    @Override public Sound getPlaceSound() { return sound(handle.getPlaceSound()); }
    @Override public Sound getHitSound() { return sound(handle.getHitSound()); }
    @Override public Sound getFallSound() { return sound(handle.getFallSound()); }

    private static Sound sound(SoundEvent event) {
        Sound sound = CraftSound.getBukkit(event);
        if (sound == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_SOUND: " + event.getLocation());
        return sound;
    }
}
