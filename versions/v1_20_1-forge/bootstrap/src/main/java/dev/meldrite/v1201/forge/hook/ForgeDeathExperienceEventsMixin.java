package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDeathEvents;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ForgeEventFactory.class, remap = false)
public abstract class ForgeDeathExperienceEventsMixin {
    @WrapOperation(method = "getExperienceDrop", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"),
            require = 1)
    private static boolean meldrite$observeExperienceVeto(IEventBus bus, Event event, Operation<Boolean> original) {
        boolean cancelled = original.call(bus, event);
        if (event instanceof LivingExperienceDropEvent experience) {
            NativeDeathEvents.nativeExperienceResult(experience.getEntity(), cancelled);
        }
        return cancelled;
    }
}
