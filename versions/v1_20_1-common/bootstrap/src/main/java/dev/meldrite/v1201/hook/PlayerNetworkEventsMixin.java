package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeEntityToggleEvents;
import dev.meldrite.v1201.compat.NativeGameModeChanges;
import dev.meldrite.v1201.compat.NativePlayerChat;
import dev.meldrite.v1201.compat.NativePlayerMovement;
import java.util.Set;
import net.minecraft.commands.CommandSigningContext;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.GameType;
import net.minecraft.world.InteractionHand;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerGameModeChangeEvent.Cause;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerNetworkEventsMixin {
    @Shadow public ServerPlayer player;
    @Shadow @Final private MinecraftServer server;
    @Unique private final NativePlayerMovement meldrite$movement = new NativePlayerMovement();
    @Unique private Location meldrite$packetFrom;
    @Unique private Location meldrite$moveBuffer;

    // Vanilla has already validated and acknowledged this packet and queued it on
    // the server thread. Preserve its parse/signature/execution path when unchanged.
    @WrapMethod(method = "performChatCommand")
    private void meldrite$preprocessCommand(ServerboundChatCommandPacket packet, LastSeenMessages messages, Operation<Void> original) {
        NativePlayerChat.logCommand(player.getGameProfile().getName(), "/" + packet.command());
        if (PlayerCommandPreprocessEvent.getHandlerList().getRegisteredListeners().length == 0) {
            original.call(packet, messages);
            return;
        }
        String command = NativePlayerChat.preprocessCommand((Player) NativeEntityExtensions.bukkit(player), packet.command());
        if (command == null) return;
        if (command.equals(packet.command())) original.call(packet, messages);
        else server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withSigningContext(CommandSigningContext.ANONYMOUS), command);
    }

    // The packet has reached the server thread. Decide before the timestamp and flags commit.
    @Inject(method = "handlePlayerCommand", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"), cancellable = true, require = 1)
    private void meldrite$clientToggleEvent(ServerboundPlayerCommandPacket packet, CallbackInfo callback) {
        if (!NativeEntityToggleEvents.clientCommand(player, packet.getAction())) callback.cancel();
    }

    @WrapOperation(method = "handleClientCommand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;setGameMode(Lnet/minecraft/world/level/GameType;)Z"), require = 1)
    private boolean meldrite$hardcoreModeCause(ServerPlayer player, GameType mode, Operation<Boolean> original) {
        return NativeGameModeChanges.withCause(player, Cause.HARDCORE_DEATH, null, () -> original.call(player, mode));
    }

    @Inject(method = "handleSetCarriedItem", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/player/Inventory;selected:I", opcode = Opcodes.GETFIELD),
            cancellable = true, require = 1)
    private void meldrite$heldItem(ServerboundSetCarriedItemPacket packet, CallbackInfo callback) {
        int previous = player.getInventory().selected;
        if (previous == packet.getSlot() || !NativeEntityExtensions.eventsAvailable()
                || PlayerItemHeldEvent.getHandlerList().getRegisteredListeners().length == 0) return;
        NativeEntityExtensions.requireThread(player);
        var event = new PlayerItemHeldEvent((Player) NativeEntityExtensions.bukkit(player), previous, packet.getSlot());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || player.isRemoved() || player.getInventory().selected != previous) {
            player.connection.send(new ClientboundSetCarriedItemPacket(player.getInventory().selected));
            callback.cancel();
        }
    }

    @WrapOperation(method = "handlePlayerAbilities", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/player/Abilities;flying:Z", opcode = Opcodes.PUTFIELD), require = 1)
    private void meldrite$flight(Abilities abilities, boolean flying, Operation<Void> original) {
        boolean previous = abilities.flying;
        if (previous != flying && NativeEntityExtensions.eventsAvailable()
                && PlayerToggleFlightEvent.getHandlerList().getRegisteredListeners().length != 0) {
            NativeEntityExtensions.requireThread(player);
            var event = new PlayerToggleFlightEvent((Player) NativeEntityExtensions.bukkit(player), flying);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || player.isRemoved() || abilities.flying != previous) {
                player.onUpdateAbilities();
                return;
            }
            flying &= abilities.mayfly;
        }
        original.call(abilities, flying);
    }

    @WrapOperation(method = "handleAnimate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;swing(Lnet/minecraft/world/InteractionHand;)V"), require = 1)
    private void meldrite$animation(ServerPlayer player, InteractionHand hand, Operation<Void> original) {
        if (NativeEntityExtensions.eventsAvailable()
                && PlayerAnimationEvent.getHandlerList().getRegisteredListeners().length != 0) {
            NativeEntityExtensions.requireThread(player);
            var type = hand == InteractionHand.MAIN_HAND ? PlayerAnimationType.ARM_SWING : PlayerAnimationType.OFF_ARM_SWING;
            var event = new PlayerAnimationEvent((Player) NativeEntityExtensions.bukkit(player), type);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || player.isRemoved()) return;
        }
        original.call(player, hand);
    }

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V", shift = At.Shift.AFTER), require = 1)
    private void meldrite$captureMoveOrigin(ServerboundMovePlayerPacket packet, CallbackInfo callback,
            @Share("meldrite$moveOrigin") LocalRef<Location> captured) {
        meldrite$packetFrom = null;
        if (PlayerMoveEvent.getHandlerList().getRegisteredListeners().length == 0) {
            meldrite$movement.reset();
            return;
        }
        if (!player.wonGame && !player.isRemoved()) {
            var facade = NativeEntityExtensions.bukkit(player);
            Location buffer = meldrite$moveBuffer;
            meldrite$moveBuffer = null;
            meldrite$packetFrom = buffer == null ? facade.getLocation() : facade.getLocation(buffer);
            captured.set(meldrite$packetFrom);
        }
    }

    // Both accepted walking and mounted look packets commit their final position
    // here. Rejected, invalid and unacknowledged packets never fire a move event.
    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;absMoveTo(DDDFF)V"), cancellable = true, require = 1)
    private void meldrite$moveEvent(ServerboundMovePlayerPacket packet, CallbackInfo callback,
            @Share("meldrite$moveOrigin") LocalRef<Location> captured) {
        Location before = captured.get();
        if (before == null || meldrite$packetFrom == null) return;
        // Native validation can dispatch another packet before this one reaches its commit.
        if (before != meldrite$packetFrom) {
            callback.cancel();
            return;
        }
        try {
            var facade = (Player) NativeEntityExtensions.bukkit(player);
            boolean mounted = player.isPassenger();
            double x = mounted ? before.getX() : packet.getX(before.getX());
            double y = mounted ? before.getY() : packet.getY(before.getY());
            double z = mounted ? before.getZ() : packet.getZ(before.getZ());
            float yaw = packet.getYRot(before.getYaw());
            float pitch = packet.getXRot(before.getPitch());
            // Collision validation temporarily moved the native entity. Listeners
            // must observe the original position, just as in CraftBukkit.
            player.absMoveTo(before.getX(), before.getY(), before.getZ(), before.getYaw(), before.getPitch());
            if (!meldrite$movement.move(facade, before, x, y, z, yaw, pitch,
                    from -> NativeEntityExtensions.teleport((ServerGamePacketListenerImpl) (Object) this, from))) callback.cancel();
        } finally {
            meldrite$moveBuffer = before;
        }
    }

    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("TAIL"), require = 1)
    private void meldrite$resetMoveOrigin(double x, double y, double z, float yaw, float pitch, Set<RelativeMovement> flags, CallbackInfo callback) {
        meldrite$packetFrom = null;
        meldrite$movement.reset();
    }
}
