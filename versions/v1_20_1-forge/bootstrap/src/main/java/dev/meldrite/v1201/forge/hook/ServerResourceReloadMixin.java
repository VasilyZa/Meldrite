package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.forge.bootstrap.MeldriteInitializer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/** Publishes the registry sample only after native resource application succeeds. */
@Mixin(MinecraftServer.class)
abstract class ServerResourceReloadMixin {
    @Inject(method = "reloadResources", at = @At("RETURN"), cancellable = true)
    private void meldrite$resourcesReloaded(Collection<String> packs,
                                            CallbackInfoReturnable<CompletableFuture<Void>> callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        callback.setReturnValue(callback.getReturnValue().thenRunAsync(
                () -> MeldriteInitializer.resourcesReloaded(server), server));
    }
}
