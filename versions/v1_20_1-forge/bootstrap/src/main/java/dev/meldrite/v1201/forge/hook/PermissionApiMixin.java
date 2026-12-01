package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ForgePermissionBridge;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.permission.PermissionAPI;
import net.minecraftforge.server.permission.handler.IPermissionHandler;
import net.minecraftforge.server.permission.nodes.PermissionDynamicContext;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tracks native queries after Forge's registration check, preserving the selected handler and its context array. */
@Mixin(value = PermissionAPI.class, remap = false)
public abstract class PermissionApiMixin {
    @WrapOperation(method = "getPermission", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/server/permission/handler/IPermissionHandler;getPermission(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraftforge/server/permission/nodes/PermissionNode;[Lnet/minecraftforge/server/permission/nodes/PermissionDynamicContext;)Ljava/lang/Object;"), require = 1)
    private static <T> T meldrite$onlinePermission(IPermissionHandler handler, ServerPlayer player,
            PermissionNode<T> node, PermissionDynamicContext<?>[] context, Operation<T> original) {
        return ForgePermissionBridge.withQuery(player.getUUID(), node,
                () -> original.call(handler, player, node, context));
    }

    @WrapOperation(method = "getOfflinePermission", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/server/permission/handler/IPermissionHandler;getOfflinePermission(Ljava/util/UUID;Lnet/minecraftforge/server/permission/nodes/PermissionNode;[Lnet/minecraftforge/server/permission/nodes/PermissionDynamicContext;)Ljava/lang/Object;"), require = 1)
    private static <T> T meldrite$offlinePermission(IPermissionHandler handler, UUID player,
            PermissionNode<T> node, PermissionDynamicContext<?>[] context, Operation<T> original) {
        return ForgePermissionBridge.withQuery(player, node,
                () -> original.call(handler, player, node, context));
    }
}
