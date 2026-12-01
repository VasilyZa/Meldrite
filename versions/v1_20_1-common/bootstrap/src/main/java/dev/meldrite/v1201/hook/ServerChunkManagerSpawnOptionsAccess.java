package dev.meldrite.v1201.hook;

import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the native spawn toggles used by Bukkit's world spawn flags. */
@Mixin(ServerChunkCache.class)
public interface ServerChunkManagerSpawnOptionsAccess {
    @Accessor("spawnFriendlies") boolean meldrite$spawnAnimals();
    @Accessor("spawnEnemies") boolean meldrite$spawnMonsters();
}
