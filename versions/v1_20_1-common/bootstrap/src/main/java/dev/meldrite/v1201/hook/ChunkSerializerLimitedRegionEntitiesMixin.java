package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeLimitedRegionStorage;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSerializer.class)
public abstract class ChunkSerializerLimitedRegionEntitiesMixin {
    @Inject(method = "write(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;)Lnet/minecraft/nbt/CompoundTag;",
            at = @At("HEAD"), require = 1)
    private static void meldrite$guardPendingFullSave(ServerLevel world, ChunkAccess chunk,
            CallbackInfoReturnable<CompoundTag> callback) {
        NativeLimitedRegionStorage.requireSerializable(chunk);
    }

    @WrapOperation(method = "write(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;)Lnet/minecraft/nbt/CompoundTag;",
            at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/ProtoChunk;getEntities()Ljava/util/List;"), require = 1, allow = 1)
    private static List<CompoundTag> meldrite$snapshotEntities(ProtoChunk chunk, Operation<List<CompoundTag>> original) {
        synchronized (NativeLimitedRegionStorage.LOCK) {
            NativeLimitedRegionStorage.requireSerializable(chunk);
            return NativeLimitedRegionStorage.snapshot(() -> original.call(chunk));
        }
    }
}
