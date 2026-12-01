package dev.meldrite.v1201.hook;
import dev.meldrite.v1201.compat.PaperPlayerAccess;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
/** Keeps vanilla broadcasts from overwriting a player's environment override. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerEnvironmentPacketMixin {
    @Shadow public ServerPlayer player;
    @Redirect(method = "onDisconnect", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void meldrite$kickLeaveMessage(net.minecraft.server.players.PlayerList manager, net.minecraft.network.chat.Component message, boolean overlay) {
        var state = ((PaperPlayerAccess) player).meldrite$playerState();
        if (!state.kickLeaveMessageSet) { manager.broadcastSystemMessage(message, overlay); return; }
        state.kickLeaveMessageSet = false;
        var leave = state.kickLeaveMessage; state.kickLeaveMessage = null;
        if (leave != null) manager.broadcastSystemMessage(net.minecraft.network.chat.Component.Serializer.fromJson(net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serialize(leave)), overlay);
    }
    @ModifyVariable(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V", at = @At("HEAD"), argsOnly = true)
    private Packet<?> meldrite$environment(Packet<?> packet) {
        var state = ((PaperPlayerAccess) player).meldrite$playerState();
        if (packet instanceof net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket list) {
            var entries = list.entries().stream().filter(entry -> {
                var other = player.server.getPlayerList().getPlayer(entry.profileId());
                return other == null || dev.meldrite.v1201.compat.NativePlayerVisibility.canSee(player, other);
            }).toList();
            if (entries.size() != list.entries().size()) return ((dev.meldrite.v1201.compat.NativePlayerListPacketAccess) list).meldrite$withEntries(entries);
        }
        if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket || packet instanceof net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket)
            return dev.meldrite.v1201.compat.NativePlayerEnvironment.personalize(packet, state, 0, true);
        if (!(packet instanceof ClientboundSetTimePacket) && !(packet instanceof ClientboundGameEventPacket))
            return dev.meldrite.v1201.compat.NativePlayerBorder.personalize(player, packet);
        var world = player.serverLevel();
        return dev.meldrite.v1201.compat.NativePlayerEnvironment.personalize(packet, state, world.getDayTime(),
                world.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT));
    }
}
