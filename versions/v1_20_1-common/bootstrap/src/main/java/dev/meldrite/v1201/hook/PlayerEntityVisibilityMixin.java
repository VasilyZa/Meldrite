package dev.meldrite.v1201.hook;
import dev.meldrite.v1201.compat.NativeEntityTrackerAccess;
import dev.meldrite.v1201.compat.NativePlayerVisibility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class PlayerEntityVisibilityMixin implements NativeEntityTrackerAccess {
    @Shadow @Final private Entity entity;
    @Shadow @Final private java.util.Set<net.minecraft.server.network.ServerPlayerConnection> seenBy;
    @Override public java.util.Set<net.minecraft.server.network.ServerPlayerConnection> meldrite$trackingConnections() { return seenBy; }
    @Override @Invoker("removePlayer") public abstract void meldrite$stopTracking(ServerPlayer viewer);
    @Override @Invoker("updatePlayer") public abstract void meldrite$updateTrackedStatus(ServerPlayer viewer);
    @org.spongepowered.asm.mixin.injection.Redirect(method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ChunkMap;viewDistance:I", opcode = org.objectweb.asm.Opcodes.GETFIELD))
    private int meldrite$watchDistance(net.minecraft.server.level.ChunkMap storage, ServerPlayer viewer) {
        int world = dev.meldrite.v1201.compat.NativePlayerDistances.worldView(storage);
        return dev.meldrite.v1201.compat.NativePlayerDistances.view(viewer, world);
    }
    @Inject(method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"), cancellable = true)
    private void meldrite$visibility(ServerPlayer viewer, CallbackInfo ci) {
        if (!NativePlayerVisibility.canSee(viewer, entity)) { meldrite$stopTracking(viewer); ci.cancel(); }
    }
}
