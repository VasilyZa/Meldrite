package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeWorldSettings;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerLevel.class)
public abstract class WorldSpawnSettingsMixin implements NativeWorldSettings.Access {
    @Unique private final NativeWorldSettings.State meldrite$worldSettings = new NativeWorldSettings.State();

    @Override public NativeWorldSettings.State meldrite$worldSettings() {
        return meldrite$worldSettings;
    }
}
