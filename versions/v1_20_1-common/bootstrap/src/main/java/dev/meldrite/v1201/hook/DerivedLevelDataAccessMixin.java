package dev.meldrite.v1201.hook;

import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WorldData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DerivedLevelData.class)
public interface DerivedLevelDataAccessMixin {
    @Accessor("worldData") WorldData meldrite$worldData();
    @Accessor("wrapped") ServerLevelData meldrite$wrapped();
}
