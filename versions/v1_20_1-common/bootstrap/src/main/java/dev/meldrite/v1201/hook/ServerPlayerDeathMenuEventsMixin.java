package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathMenuEventsMixin {
    @WrapMethod(method = "closeContainer", require = 1)
    private void meldrite$guardDeathClose(Operation<Void> original) {
        NativePlayerDeathEvents.closeContainer((ServerPlayer) (Object) this, original);
    }

    @WrapMethod(method = "doCloseContainer", require = 1)
    private void meldrite$ownClosingMenu(Operation<Void> original) {
        NativePlayerDeathEvents.doCloseContainer((ServerPlayer) (Object) this, original);
    }

    @WrapOperation(method = "doCloseContainer", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerPlayer;containerMenu:Lnet/minecraft/world/inventory/AbstractContainerMenu;",
            opcode = Opcodes.GETFIELD), require = 1)
    private AbstractContainerMenu meldrite$originalClosingMenu(ServerPlayer player,
                                                               Operation<AbstractContainerMenu> original) {
        return NativePlayerDeathEvents.closingMenu(player, original.call(player));
    }

    @WrapOperation(method = "doCloseContainer", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerPlayer;containerMenu:Lnet/minecraft/world/inventory/AbstractContainerMenu;",
            opcode = Opcodes.PUTFIELD), require = 1)
    private void meldrite$preserveReopenedMenu(ServerPlayer player, AbstractContainerMenu menu,
                                               Operation<Void> original) {
        if (NativePlayerDeathEvents.replaceClosedMenu(player)) original.call(player, menu);
    }
}
