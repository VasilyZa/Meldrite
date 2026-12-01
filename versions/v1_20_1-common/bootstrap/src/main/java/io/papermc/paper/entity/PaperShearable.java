package io.papermc.paper.entity;

import dev.meldrite.v1201.compat.NativeEntityExtensions;

public interface PaperShearable extends Shearable {
    net.minecraft.world.entity.Shearable getHandle();
    @Override default boolean readyToBeSheared() { return getHandle().readyForShearing(); }
    @Override default void shear(net.kyori.adventure.sound.Sound.Source source) {
        NativeEntityExtensions.requireThread((net.minecraft.world.entity.Entity) getHandle());
        var category = switch (java.util.Objects.requireNonNull(source, "source")) {
            case RECORD -> net.minecraft.sounds.SoundSource.RECORDS;
            case BLOCK -> net.minecraft.sounds.SoundSource.BLOCKS;
            case PLAYER -> net.minecraft.sounds.SoundSource.PLAYERS;
            default -> net.minecraft.sounds.SoundSource.valueOf(source.name());
        };
        getHandle().shear(category);
    }
}
