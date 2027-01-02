package dev.meldrite.v1201.hook;

import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LayerLightSectionStorage.class)
public interface LightSectionSnapshotAccess {
    @Invoker("getDataLayer") DataLayer meldrite$dataLayer(long section, boolean updating);
}
