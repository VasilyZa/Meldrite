package dev.meldrite.v1201.hook;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Allows world callbacks to change the live level map during native tick traversal. */
@Mixin(MinecraftServer.class)
public abstract class WorldTickIterationMixin {
    @WrapOperation(method = "tickChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"), require = 1)
    private Iterable<ServerLevel> meldrite$worldSnapshot(MinecraftServer server, Operation<Iterable<ServerLevel>> original) {
        return ImmutableList.copyOf(original.call(server));
    }
}
