package dev.meldrite.v1201.hook;

import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;

/** Mixin-config anchor for the Paper constructor transform applied by MeldriteMixinPlugin. */
@Mixin(ClientboundSectionBlocksUpdatePacket.class)
public abstract class NativeSectionBlockPacketMixin { }
