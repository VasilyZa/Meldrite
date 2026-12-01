package dev.meldrite.v1201.hook;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkMap.class)
public interface PlayerEntityTrackersAccess {
    @Accessor("entityMap") Int2ObjectMap<?> meldrite$entityTrackers();
    @Accessor("level") ServerLevel meldrite$trackingLevel();
}
