package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;

public interface NativePlayerListPacketAccess {
    ClientboundPlayerInfoUpdatePacket meldrite$withEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}
