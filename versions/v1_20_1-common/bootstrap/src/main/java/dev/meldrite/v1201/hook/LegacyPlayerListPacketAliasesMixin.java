package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;

/** Legacy packet accessors for native player-list data. */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public abstract class LegacyPlayerListPacketAliasesMixin {
    public EnumSet<ClientboundPlayerInfoUpdatePacket.Action> b() {
        return ((ClientboundPlayerInfoUpdatePacket) (Object) this).actions();
    }

    public List<ClientboundPlayerInfoUpdatePacket.Entry> e() {
        return ((ClientboundPlayerInfoUpdatePacket) (Object) this).entries();
    }
}
