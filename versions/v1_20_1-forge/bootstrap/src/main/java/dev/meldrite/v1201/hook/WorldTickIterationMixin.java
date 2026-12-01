package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.WorldLifecycleAccess;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Extends the native tick ownership boundary across Forge's surrounding level events. */
@Mixin(MinecraftServer.class)
public abstract class WorldTickIterationMixin {
    @Unique private WorldLifecycleAccess meldrite$tickingLevel;

    @WrapMethod(method = "tickChildren")
    private void meldrite$releaseTickOwnership(BooleanSupplier hasTimeLeft, Operation<Void> original) {
        WorldLifecycleAccess previous = meldrite$tickingLevel;
        meldrite$tickingLevel = null;
        try {
            original.call(hasTimeLeft);
        } finally {
            if (meldrite$tickingLevel != null) meldrite$tickingLevel.meldrite$endWorldTick();
            meldrite$tickingLevel = previous;
        }
    }

    @WrapOperation(method = "tickChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onPreLevelTick(Lnet/minecraft/world/level/Level;Ljava/util/function/BooleanSupplier;)V",
            remap = false), require = 1)
    private void meldrite$beforeTick(Level level, BooleanSupplier hasTimeLeft, Operation<Void> original) {
        var access = (WorldLifecycleAccess) level;
        if (access.meldrite$worldClosed()) return;
        access.meldrite$beginWorldTick();
        meldrite$tickingLevel = access;
        original.call(level, hasTimeLeft);
    }

    @WrapOperation(method = "tickChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onPostLevelTick(Lnet/minecraft/world/level/Level;Ljava/util/function/BooleanSupplier;)V",
            remap = false), require = 1)
    private void meldrite$afterTick(Level level, BooleanSupplier hasTimeLeft, Operation<Void> original) {
        var access = (WorldLifecycleAccess) level;
        if (access.meldrite$worldClosed()) return;
        try { original.call(level, hasTimeLeft); }
        finally {
            access.meldrite$endWorldTick();
            meldrite$tickingLevel = null;
        }
    }
}
