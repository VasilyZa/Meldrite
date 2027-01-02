package dev.meldrite.v1201.hook;

import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightEngine.class)
public interface LightEngineSnapshotAccess {
    @Accessor("storage") LayerLightSectionStorage<?> meldrite$lightStorage();
}
