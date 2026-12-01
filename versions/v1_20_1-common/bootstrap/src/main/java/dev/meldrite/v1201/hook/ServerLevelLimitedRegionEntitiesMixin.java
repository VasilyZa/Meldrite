package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelLimitedRegionEntitiesMixin {
    @Inject(method = "addEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), require = 1)
    private void meldrite$guardLiveEntity(Entity entity, CallbackInfoReturnable<Boolean> callback) {
        meldrite$guardEntityTree(entity);
    }

    @Inject(method = "addPlayer(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"), require = 1)
    private void meldrite$guardLivePlayer(ServerPlayer player, CallbackInfo callback) {
        meldrite$guardEntityTree(player);
    }

    @WrapMethod(method = {"addLegacyChunkEntities(Ljava/util/stream/Stream;)V",
            "addWorldGenChunkEntities(Ljava/util/stream/Stream;)V"}, require = 2)
    private void meldrite$guardLoadedEntities(Stream<Entity> entities, Operation<Void> original) {
        // Guard on consumption so native decoding and Forge join callbacks retain their ordering.
        original.call(entities.peek(ServerLevelLimitedRegionEntitiesMixin::meldrite$guardEntityTree));
    }

    @Unique
    private static void meldrite$guardEntityTree(Entity entity) {
        // Check the whole tree before a live root could retain a detached passenger.
        entity.getSelfAndPassengers().forEach(NativeLimitedRegionEntities::guardLiveInsertion);
    }
}
