package dev.meldrite.v1201.hook;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Compatibility entry points used by 1.20-era Paper plugins. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class LegacyNmsAliasesMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void meldrite$syncLegacyConnection(MinecraftServer server,
            net.minecraft.network.Connection connection, ServerPlayer player, CallbackInfo ci) {
        meldrite$setLegacyPlayerField(player, "b");
        meldrite$setLegacyPlayerField(player, "f");
        meldrite$setLegacyPlayerField(player, "g");
    }

    @Unique
    private void meldrite$setLegacyPlayerField(ServerPlayer player, String name) {
        try {
            var field = player.getClass().getField(name);
            field.set(player, this);
        } catch (ReflectiveOperationException | IllegalArgumentException failure) {
            throw new IllegalStateException("MELDRITE_LEGACY_CONNECTION_ALIAS_UNAVAILABLE: "
                    + player.getClass().getName() + "." + name, failure);
        }
    }

    public void a(Packet<?> packet) {
        ((ServerGamePacketListenerImpl) (Object) this).send(packet);
    }

    public void b(Packet<?> packet) {
        ((ServerGamePacketListenerImpl) (Object) this).send(packet);
    }
}
