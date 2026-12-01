package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.forge.bootstrap.MeldriteInitializer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Covers native shutdown paths that reach stopServer before Forge's stopping event. */
@Mixin(MinecraftServer.class)
abstract class ServerLifecycleMixin {
    @Inject(method = "stopServer", at = @At("HEAD"))
    private void meldrite$stopping(CallbackInfo callback) {
        MeldriteInitializer.stopping((MinecraftServer) (Object) this);
    }
}
