package dev.meldrite.v1201.hook;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Save callbacks may create or unload other worlds during the native traversal. */
@Mixin(MinecraftServer.class)
public abstract class WorldSaveIterationMixin {
    @WrapOperation(method = "saveAllChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"), require = 2)
    private Iterable<ServerLevel> meldrite$saveSnapshot(MinecraftServer server,
            Operation<Iterable<ServerLevel>> original) {
        return ImmutableList.copyOf(original.call(server));
    }
}
