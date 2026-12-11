package dev.meldrite.v1201.hook;

import java.nio.file.Path;
import net.minecraft.server.Eula;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the target path configured for Minecraft's {@link Eula} check. */
@Mixin(Eula.class)
public interface EulaPathAccess {
    @Accessor("file")
    Path meldrite$getFile();
}
