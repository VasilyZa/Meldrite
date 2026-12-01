package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativePlayerListPacketAccess;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/** Makes a detached copy: broadcast packets are shared by several viewers. */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public abstract class PlayerListVisibilityPacketMixin implements NativePlayerListPacketAccess {
    @Shadow @Final private java.util.EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions;
    @Shadow @Final @Mutable private java.util.List<ClientboundPlayerInfoUpdatePacket.Entry> entries;
    @Override public ClientboundPlayerInfoUpdatePacket meldrite$withEntries(java.util.List<ClientboundPlayerInfoUpdatePacket.Entry> selected) {
        var copy = new ClientboundPlayerInfoUpdatePacket(actions.clone(), java.util.List.of());
        ((PlayerListVisibilityPacketMixin) (Object) copy).entries = java.util.List.copyOf(selected);
        return copy;
    }
}
