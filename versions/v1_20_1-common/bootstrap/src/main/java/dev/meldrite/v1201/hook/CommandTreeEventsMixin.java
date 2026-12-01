package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import dev.meldrite.v1201.compat.NativeCommandTreeEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class CommandTreeEventsMixin {
    @Inject(method = "sendCommands", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$disabledTree(ServerPlayer player, CallbackInfo callback) {
        if (org.spigotmc.SpigotConfig.tabComplete < 0) {
            player.connection.send(new ClientboundCommandsPacket(new RootCommandNode<>()));
            callback.cancel();
        }
    }

    @WrapOperation(method = "fillUsableCommands", at = @At(value = "INVOKE",
            target = "Lcom/mojang/brigadier/tree/CommandNode;canUse(Ljava/lang/Object;)Z"), require = 1)
    private boolean meldrite$visibleNode(CommandNode<CommandSourceStack> node, Object source, Operation<Boolean> original) {
        return NativeCommandTreeEvents.isNameVisible(node.getName()) && original.call(node, source);
    }

    @Inject(method = "sendCommands", at = @At(value = "NEW",
            target = "net/minecraft/network/protocol/game/ClientboundCommandsPacket"), require = 1)
    private void meldrite$prepareClientTree(ServerPlayer player, CallbackInfo callback,
            @Local RootCommandNode<SharedSuggestionProvider> root) {
        NativeCommandTreeEvents.prepare(player, root);
    }
}
