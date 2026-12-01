package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeWorldLifecycle;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Closes native I/O resources while honoring an explicit Bukkit unload(save=false). */
public final class WorldDiscardMixin {
    private WorldDiscardMixin() { }

    @Mixin(ServerChunkCache.class)
    public abstract static class Chunks {
        @WrapOperation(method = "close", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/server/level/ServerChunkCache;save(Z)V"), require = 1)
        private void meldrite$discard(ServerChunkCache cache, boolean flush, Operation<Void> original) {
            if (!NativeWorldLifecycle.discarding()) original.call(cache, flush);
        }
    }

    @Mixin(PersistentEntitySectionManager.class)
    public abstract static class Entities {
        @WrapOperation(method = "close", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/level/entity/PersistentEntitySectionManager;saveAll()V"), require = 1)
        private void meldrite$discard(PersistentEntitySectionManager<?> manager, Operation<Void> original) {
            if (!NativeWorldLifecycle.discarding()) original.call(manager);
        }
    }
}
