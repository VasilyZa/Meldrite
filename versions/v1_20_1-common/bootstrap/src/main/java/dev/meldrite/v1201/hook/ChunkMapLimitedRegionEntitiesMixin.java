package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeLimitedRegionFullChunkAccess;
import dev.meldrite.v1201.compat.NativeLimitedRegionLiveEntities;
import dev.meldrite.v1201.compat.NativeLimitedRegionStorage;
import com.mojang.datafixers.util.Either;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
public abstract class ChunkMapLimitedRegionEntitiesMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow @Final private BlockableEventLoop<Runnable> mainThreadExecutor;

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/ChunkStatus;generate(Ljava/util/concurrent/Executor;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Lnet/minecraft/server/level/ThreadedLevelLightEngine;Ljava/util/function/Function;Ljava/util/List;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> meldrite$snapshotLiveNeighbours(
            ChunkStatus status, Executor executor, ServerLevel world, ChunkGenerator generator,
            StructureTemplateManager structures, ThreadedLevelLightEngine light,
            Function<ChunkAccess, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> full,
            List<ChunkAccess> dependencies,
            Operation<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        return NativeLimitedRegionLiveEntities.generate(status, world, dependencies, executor, mainThreadExecutor,
                () -> original.call(status, executor, world, generator, structures, light, full, dependencies));
    }

    @WrapOperation(method = "*", at = @At(value = "NEW", target =
            "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)Lnet/minecraft/world/level/chunk/LevelChunk;"),
            require = 1, allow = 1)
    private LevelChunk meldrite$guardFullHandoff(ServerLevel world, ProtoChunk chunk,
            LevelChunk.PostLoadProcessor processor, Operation<LevelChunk> original) {
        var handoff = NativeLimitedRegionStorage.handoff(chunk, world, processor);
        LevelChunk result = original.call(world, chunk, handoff);
        if (!(result instanceof NativeLimitedRegionFullChunkAccess access)) {
            throw new IllegalStateException("GENERATION_ENTITY_FULL_STORAGE_MIXIN_MISSING");
        }
        access.meldrite$bindEntityHandoff(handoff);
        return result;
    }

    // The post-load processor is a differently named synthetic method on each loader.
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/ProtoChunk;getEntities()Ljava/util/List;"), require = 1, allow = 1)
    private List<CompoundTag> meldrite$handoffEntities(ProtoChunk chunk, Operation<List<CompoundTag>> original) {
        return NativeLimitedRegionStorage.handoffEntities(chunk, level, () -> original.call(chunk));
    }

    @WrapOperation(method = "postLoadProtoChunk", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/EntityType;loadEntitiesRecursive(Ljava/util/List;Lnet/minecraft/world/level/Level;)Ljava/util/stream/Stream;"),
            require = 1, allow = 1)
    private static Stream<Entity> meldrite$prepareEntireBatch(List<? extends Tag> tags, Level world,
            Operation<Stream<Entity>> original) {
        return NativeLimitedRegionStorage.prepareEntities(tags, world, () -> original.call(tags, world));
    }

    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), require = 1)
    private void meldrite$guardPendingFullSave(ChunkAccess chunk, CallbackInfoReturnable<Boolean> callback) {
        // ChunkMap clears the dirty flag before invoking ChunkSerializer inside its catch block.
        NativeLimitedRegionLiveEntities.requireEntitySave(((ServerWorldPaperAccessMixin) level).meldrite$entityManager());
        NativeLimitedRegionStorage.requireSerializable(chunk);
    }
}
