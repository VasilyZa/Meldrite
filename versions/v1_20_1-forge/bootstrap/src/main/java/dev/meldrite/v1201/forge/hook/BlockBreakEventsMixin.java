package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ForgeBlockBreakEvents;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Runs Bukkit after all Forge listeners and before Forge commits cancellation and experience. */
@Mixin(value = ForgeHooks.class, remap = false)
public abstract class BlockBreakEventsMixin {
    @WrapOperation(method = "onBlockBreakEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"),
            require = 1)
    private static boolean meldrite$coordinateBreak(IEventBus bus, Event event, Operation<Boolean> original) {
        original.call(bus, event);
        return ForgeBlockBreakEvents.afterForge((BlockEvent.BreakEvent) event);
    }
}
