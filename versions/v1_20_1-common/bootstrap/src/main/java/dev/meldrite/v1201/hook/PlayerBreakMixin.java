package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.bridge.ActionDecision;
import dev.meldrite.v1201.compat.NativeBlockBreakContext;
import dev.meldrite.v1201.bridge.BlockBreakBridge;
import dev.meldrite.v1201.bridge.HookGateway;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Thin native ingress; all event construction and policy remain in the profile. */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerBreakMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean meldrite$breakScope(BlockPos position, Operation<Boolean> original) {
        try (var context = NativeBlockBreakContext.open(player, position)) {
            return context.complete(original.call(position));
        }
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void meldrite$beforeBreak(BlockPos position, CallbackInfoReturnable<Boolean> callback) {
        ActionDecision decision = HookGateway.current().before(player, position);
        var context = NativeBlockBreakContext.current(player, position);
        if (context != null) decision.blockBreak().ifPresent(changes -> context.dropItems(changes.dropItems()));
        if (BlockBreakBridge.apply(player, position, decision)) callback.setReturnValue(false);
        else if (context != null) context.approved();
    }
}
