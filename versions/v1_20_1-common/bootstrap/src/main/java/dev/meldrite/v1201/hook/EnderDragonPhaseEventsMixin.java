package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeDragonPhaseProjection;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import java.util.Objects;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.EnderDragonChangePhaseEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EnderDragonPhaseManager.class)
public abstract class EnderDragonPhaseEventsMixin {
    @Shadow @Final private EnderDragon dragon;
    @Shadow private DragonPhaseInstance currentPhase;
    @Unique private boolean meldrite$dispatchingPhase;
    @Unique private long meldrite$phaseRevision;

    @WrapMethod(method = "setPhase", require = 1)
    private void meldrite$changePhase(EnderDragonPhase<?> requested, Operation<Void> original) {
        Objects.requireNonNull(requested, "phase");
        DragonPhaseInstance previous = currentPhase;
        if (previous != null && previous.getPhase() == requested) {
            original.call(requested);
            return;
        }
        // Construction establishes HOVER before the dragon has a publishable entity facade.
        if (previous == null || dragon.level().isClientSide || !NativeEntityExtensions.eventsAvailable()
                || meldrite$dispatchingPhase) {
            meldrite$phaseRevision++;
            original.call(requested);
            return;
        }
        NativeEntityExtensions.requireThread(dragon);
        var from = NativeDragonPhaseProjection.find(previous.getPhase());
        var to = NativeDragonPhaseProjection.find(requested);
        if (from == null || to == null) {
            meldrite$phaseRevision++;
            original.call(requested);
            return;
        }
        var event = new EnderDragonChangePhaseEvent((org.bukkit.entity.EnderDragon) NativeEntityExtensions.bukkit(dragon), from, to);
        long revision = meldrite$phaseRevision;
        meldrite$dispatchingPhase = true;
        try {
            Bukkit.getPluginManager().callEvent(event);
        } finally {
            meldrite$dispatchingPhase = false;
        }
        // A listener's explicit phase change takes ownership of the transition, including A -> B -> A.
        if (event.isCancelled() || revision != meldrite$phaseRevision || dragon.isRemoved()) return;
        EnderDragonPhase<?> selected = NativeDragonPhaseProjection.nativePhase(event.getNewPhase());
        meldrite$phaseRevision++;
        original.call(selected);
    }
}
