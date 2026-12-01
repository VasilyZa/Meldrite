package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeChunkPersistentDataAccess;
import dev.meldrite.v1201.compat.NativeChunkPopulationAccess;
import dev.meldrite.v1201.compat.NativeBlockPopulation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSerializer.class)
public abstract class ChunkSerializerPersistentDataMixin {
    @Inject(method = "write", at = @At("RETURN"))
    private static void meldrite$savePersistentData(ServerLevel world, ChunkAccess chunk, CallbackInfoReturnable<CompoundTag> callback) {
        ChunkAccess owner = chunk instanceof ImposterProtoChunk wrapper ? wrapper.getWrapped() : chunk;
        CraftPersistentDataContainer values = ((NativeChunkPersistentDataAccess) owner).meldrite$getPersistentDataContainer();
        if (!values.isEmpty()) callback.getReturnValue().put("BukkitValues", values.toTagCompound());
        int population = ((NativeChunkPopulationAccess) owner).meldrite$getLegacyPopulationState();
        if (population != NativeBlockPopulation.COMPLETE) {
            callback.getReturnValue().putInt("MeldriteLegacyPopulation",
                    population == NativeBlockPopulation.RUNNING ? NativeBlockPopulation.FAILED : population);
        }
    }

    @Inject(method = "read", at = @At("RETURN"))
    private static void meldrite$loadPersistentData(ServerLevel world, PoiManager poi, ChunkPos position,
            CompoundTag nbt, CallbackInfoReturnable<ProtoChunk> callback) {
        ProtoChunk loaded = callback.getReturnValue();
        // Full chunks leave deserialization inside a temporary generation wrapper.
        ChunkAccess owner = loaded instanceof ImposterProtoChunk wrapper ? wrapper.getWrapped() : loaded;
        if (nbt.contains("BukkitValues", Tag.TAG_COMPOUND)) {
            ((NativeChunkPersistentDataAccess) owner).meldrite$loadPersistentData(nbt.getCompound("BukkitValues"));
        }
        if (nbt.contains("MeldriteLegacyPopulation")) {
            if (!nbt.contains("MeldriteLegacyPopulation", Tag.TAG_INT)) {
                throw new IllegalStateException("INVALID_LEGACY_POPULATION_TAG " + position);
            }
            int population = nbt.getInt("MeldriteLegacyPopulation");
            ((NativeChunkPopulationAccess) owner).meldrite$setLegacyPopulationState(
                    population == NativeBlockPopulation.RUNNING ? NativeBlockPopulation.FAILED : population);
        }
    }
}
