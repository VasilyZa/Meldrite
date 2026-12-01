package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerInventoryEventsMixin {
    @WrapMethod(method = "openMenu")
    private java.util.OptionalInt meldrite$openMenu(MenuProvider factory,
            Operation<java.util.OptionalInt> original) {
        InventoryEventBridge.pushCloseReason(org.bukkit.event.inventory.InventoryCloseEvent.Reason.OPEN_NEW);
        try {
            return original.call(factory == null ? null
                    : InventoryEventBridge.wrapOpenFactory((ServerPlayer) (Object) this, factory));
        } finally {
            InventoryEventBridge.popCloseReason();
        }
    }
}
