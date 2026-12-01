package dev.meldrite.v1201.hook;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import org.spongepowered.asm.mixin.Mixin;

/** Header/footer aliases used by older packet adapters. */
@Mixin(ClientboundTabListPacket.class)
public abstract class LegacyPlayerListHeaderAliasesMixin {
    public Component header() {
        return ((ClientboundTabListPacket) (Object) this).getHeader();
    }

    public Component footer() {
        return ((ClientboundTabListPacket) (Object) this).getFooter();
    }
}
