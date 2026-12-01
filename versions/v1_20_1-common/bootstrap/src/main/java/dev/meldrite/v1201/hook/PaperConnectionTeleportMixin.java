package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.Location;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PaperConnectionTeleportMixin {
    public void teleport(Location destination) {
        NativeEntityExtensions.teleport((ServerGamePacketListenerImpl) (Object) this, destination);
    }
}
