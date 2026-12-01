package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativePlayerSessionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerDisconnectEventsMixin {
    @Shadow public ServerPlayer player;
    @WrapMethod(method = "onDisconnect")
    private void meldrite$disconnectEvent(Component reason, Operation<Void> original) {
        NativePlayerSessionEvents.disconnect(player, () -> original.call(reason));
    }
}
