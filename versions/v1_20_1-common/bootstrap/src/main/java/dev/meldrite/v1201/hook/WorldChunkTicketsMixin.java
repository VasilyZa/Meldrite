package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeChunkTickets;
import dev.meldrite.v1201.compat.NativeWorldSettings;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class WorldChunkTicketsMixin {
    @WrapOperation(method = "setDefaultSpawnPos", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerChunkCache;removeRegionTicket(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;)V"), require = 1, allow = 1)
    private void meldrite$removeOldSpawnTicket(ServerChunkCache chunks, TicketType<?> type, ChunkPos position,
            int distance, Object value, Operation<Void> original) {
        if (type == TicketType.START && distance == 11 && value == Unit.INSTANCE) {
            NativeWorldSettings.updateSpawnTicket((ServerLevel) (Object) this, position, false);
        } else {
            original.call(chunks, type, position, distance, value);
        }
    }

    @WrapOperation(method = "setDefaultSpawnPos", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerChunkCache;addRegionTicket(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;)V"), require = 1, allow = 1)
    private void meldrite$addNewSpawnTicket(ServerChunkCache chunks, TicketType<?> type, ChunkPos position,
            int distance, Object value, Operation<Void> original) {
        if (type == TicketType.START && distance == 11 && value == Unit.INSTANCE) {
            NativeWorldSettings.updateSpawnTicket((ServerLevel) (Object) this, position, true);
        } else {
            original.call(chunks, type, position, distance, value);
        }
    }

    @WrapMethod(method = "close")
    private void meldrite$closeChunkTickets(Operation<Void> original) throws Throwable {
        ServerLevel world = (ServerLevel) (Object) this;
        Throwable failure = null;
        try { NativeChunkTickets.releaseWorld(world); }
        catch (Throwable cleanup) { failure = cleanup; }
        try {
            original.call();
        } catch (Throwable closed) {
            if (failure == null) failure = closed;
            else if (failure != closed) failure.addSuppressed(closed);
        } finally {
            // WorldLifecycleMixin marks close as terminal even when task/storage cleanup reports a failure.
            NativeChunkTickets.forgetWorld(world);
        }
        if (failure != null) throw failure;
    }
}
