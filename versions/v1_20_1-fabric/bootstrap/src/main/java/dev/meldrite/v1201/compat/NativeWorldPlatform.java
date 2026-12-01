package dev.meldrite.v1201.compat;

import java.nio.file.Path;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.storage.WorldData;

/** Fabric's world callbacks. Vanilla owns its level metadata and forced-chunk format. */
public final class NativeWorldPlatform {
    private NativeWorldPlatform() { }

    public static void loaded(ServerLevel world) {
        ServerWorldEvents.LOAD.invoker().onWorldLoad(world.getServer(), world);
    }
    public static void unloaded(ServerLevel world) {
        ServerWorldEvents.UNLOAD.invoker().onWorldUnload(world.getServer(), world);
    }
    /** Fabric adds no Forge-style level.dat extension to the native metadata. */
    public static void readAdditional(CompoundTag root, Path folder) { }
    /** NativeWorldData has already encoded the complete vanilla metadata. */
    public static void writeAdditional(WorldData data, CompoundTag root) { }
    /** Vanilla forced chunks are restored by the shared lifecycle before this extension point. */
    public static void restoreTickets(ServerLevel world, ForcedChunksSavedData data) { }
}
