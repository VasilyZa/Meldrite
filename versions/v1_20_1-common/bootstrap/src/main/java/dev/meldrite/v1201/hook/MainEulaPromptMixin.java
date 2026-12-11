package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.console.ConsoleEulaPrompt;
import dev.meldrite.v1201.console.ConsoleOptions;
import java.nio.file.Path;
import net.minecraft.server.Eula;
import net.minecraft.server.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Allows accepting the Minecraft EULA directly from an interactive console before vanilla aborts startup. */
@Mixin(Main.class)
public abstract class MainEulaPromptMixin {
    @WrapOperation(method = "main", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/Eula;hasAgreedToEULA()Z"), require = 1)
    private static boolean meldrite$promptInteractiveEula(Eula eula, Operation<Boolean> original) {
        if (original.call(eula)) {
            return true;
        }
        if (ConsoleOptions.initSettings()) {
            return false;
        }
        Path file = ((EulaPathAccess) eula).meldrite$getFile();
        return ConsoleEulaPrompt.promptIfInteractive(file != null ? file : Path.of("eula.txt"));
    }
}
