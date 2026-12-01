package dev.meldrite.v1201.hook;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerContainerCounterMixin {
    @Shadow private int containerCounter;
    @Shadow protected abstract void shadow$nextContainerCounter();

    public int nextContainerCounter() {
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread((ServerPlayer) (Object) this);
        shadow$nextContainerCounter();
        return containerCounter;
    }
}
