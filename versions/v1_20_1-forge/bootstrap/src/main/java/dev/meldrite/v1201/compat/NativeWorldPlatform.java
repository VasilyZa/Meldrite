package dev.meldrite.v1201.compat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.RegistryManager;

/** Retains Forge world-array invalidation, native events, registry metadata and Mod chunk tickets. */
public final class NativeWorldPlatform {
    private NativeWorldPlatform() { }

    public static void loaded(ServerLevel world) {
        world.getServer().markWorldsDirty();
        MinecraftForge.EVENT_BUS.post(new LevelEvent.Load(world));
    }
    public static void unloaded(ServerLevel world) {
        world.getServer().markWorldsDirty();
        MinecraftForge.EVENT_BUS.post(new LevelEvent.Unload(world));
    }
    public static void readAdditional(CompoundTag root, Path folder) {
        CompoundTag primary = root;
        try {
            primary = NbtIo.readCompressed(folder.resolve("level.dat").toFile());
        } catch (IOException | RuntimeException unreadablePrimary) {
            // NativeWorldData owns backup recovery when the primary NBT cannot be decoded.
        }
        Map<ResourceLocation, ForgeRegistry.Snapshot> active = RegistryManager.ACTIVE.takeSnapshot(true);
        // A level.dat_old retry must also reject an incompatible, readable primary snapshot.
        ForgeWorldRegistries.validate(primary, active, folder.toString());
        if (!primary.equals(root)) ForgeWorldRegistries.validate(root, active, folder.toString());

        CompoundTag additional = root.copy();
        additional.getCompound("fml").remove("Registries");
        ForgeHooks.readAdditionalLevelSaveData(additional, new LevelStorageSource.LevelDirectory(folder));
        // ModMismatchEvent listeners can change registry metadata while the native callback is running.
        active = RegistryManager.ACTIVE.takeSnapshot(true);
        ForgeWorldRegistries.validate(primary, active, folder.toString());
        CompoundTag reconciled = ForgeWorldRegistries.reconcile(root, active, folder.toString());
        CompoundTag metadata = root.getCompound("fml").copy();
        metadata.put("Registries", reconciled);
        root.put("fml", metadata);
    }
    public static void writeAdditional(WorldData data, CompoundTag root) {
        ForgeWorldRegistries.validate(root, RegistryManager.ACTIVE.takeSnapshot(true), data.getLevelName());
        CompoundTag generated = new CompoundTag();
        ForgeHooks.writeAdditionalLevelSaveData(data, generated);
        // Validate the snapshot selected by the writer as well as the pre-hook process snapshot.
        CompoundTag reconciled = ForgeWorldRegistries.reconcileForSave(root, generated, data.getLevelName());
        CompoundTag additional = root.getCompound("fml").copy();
        CompoundTag generatedAdditional = generated.getCompound("fml");
        additional.merge(generatedAdditional);
        // Retain empty removed registries, reserved dummy IDs and opaque registry extension metadata.
        additional.put("Registries", reconciled);
        root.put("fml", additional);
    }
    public static void restoreTickets(ServerLevel world, ForcedChunksSavedData data) {
        ForgeChunkManager.reinstatePersistentChunks(world, data);
    }
}
