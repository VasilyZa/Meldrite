package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.compat.ForgePermissionBridge;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Supplies a Bukkit fallback only when a handler asks for a boolean node's default resolver. */
@Mixin(value = PermissionNode.class, remap = false)
public abstract class PermissionNodeMixin<T> {
    @Inject(method = "getDefaultResolver", at = @At("RETURN"), cancellable = true, require = 1)
    @SuppressWarnings("unchecked")
    private void meldrite$bukkitDefault(CallbackInfoReturnable<PermissionNode.PermissionResolver<T>> callback) {
        callback.setReturnValue(ForgePermissionBridge.defaultResolver(
                (PermissionNode<T>) (Object) this, callback.getReturnValue()));
    }
}
