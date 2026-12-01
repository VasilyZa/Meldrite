package dev.meldrite.v1201.hook;

import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PrimaryLevelData.class)
public interface LevelPropertiesAccessMixin {
    @Accessor("settings") LevelSettings meldrite$levelInfo();
    @Accessor("settings") void meldrite$levelInfo(LevelSettings value);
}
