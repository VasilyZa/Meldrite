package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntitySpawnEvents;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Captures the actual reason even when a Mod cancels finalization while allowing insertion. */
@Mixin(value = ForgeEventFactory.class, remap = false)
public abstract class MobSpawnReasonMixin {
    @WrapOperation(method = {"onFinalizeSpawn", "onFinalizeSpawnSpawner"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"), require = 2)
    private static boolean meldrite$rememberSpawnReason(IEventBus bus, Event event, Operation<Boolean> original) {
        var spawn = (MobSpawnEvent.FinalizeSpawn) event;
        NativeEntitySpawnEvents.remember(spawn.getEntity(), spawn.getSpawnType());
        return original.call(bus, event);
    }
}
