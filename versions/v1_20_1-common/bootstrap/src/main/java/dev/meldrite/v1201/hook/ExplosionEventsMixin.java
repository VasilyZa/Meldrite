package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ExplosionEventAccess;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.bukkit.event.block.BlockIgniteEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
public abstract class ExplosionEventsMixin implements ExplosionEventAccess {
    @Shadow @Final private Level level;
    @Shadow @Final private Entity source;
    @Shadow @Final private double x;
    @Shadow @Final private double y;
    @Shadow @Final private double z;
    @Shadow @Final private float radius;
    @Shadow @Final private Explosion.BlockInteraction blockInteraction;
    @Shadow public abstract List<BlockPos> getToBlow();
    @Shadow public abstract boolean interactsWithBlocks();
    @Unique private boolean meldrite$cancelled;
    @Unique private boolean meldrite$finalizing;
    @Unique private boolean meldrite$eventYield;
    @Unique private float meldrite$yield;

    @Override public boolean meldrite$wasCancelled() { return meldrite$cancelled; }
    @Override public void meldrite$markCancelled() { meldrite$cancelled = true; }

    @WrapMethod(method = "finalizeExplosion", require = 1)
    private void meldrite$finalization(boolean particles, Operation<Void> original) {
        if (meldrite$finalizing) throw new IllegalStateException("EXPLOSION_FINALIZATION_REENTRY");
        meldrite$finalizing = true;
        meldrite$eventYield = false;
        try {
            original.call(particles);
        } finally {
            meldrite$finalizing = false;
            meldrite$eventYield = false;
        }
    }

    @Inject(method = "finalizeExplosion", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$blocks(boolean particles, CallbackInfo callback) {
        if (meldrite$cancelled) {
            callback.cancel();
            return;
        }
        if (!(level instanceof ServerLevel world) || !NativeEntityExtensions.eventsAvailable()) return;
        NativeEntityExtensions.requireThread(world);
        if (!interactsWithBlocks()) return;
        var result = NativeExplosionEvents.blocks(world, source, x, y, z, radius, blockInteraction, getToBlow());
        getToBlow().clear();
        getToBlow().addAll(result.positions());
        meldrite$cancelled = result.cancelled();
        meldrite$yield = result.yield();
        meldrite$eventYield = true;
        if (meldrite$cancelled) callback.cancel();
    }

    @WrapOperation(method = "finalizeExplosion", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDrops(Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Ljava/util/List;"),
            require = 1)
    private List<ItemStack> meldrite$lootYield(BlockState state, LootParams.Builder loot,
            Operation<List<ItemStack>> original) {
        if (meldrite$eventYield) {
            loot.withOptionalParameter(LootContextParams.EXPLOSION_RADIUS,
                    meldrite$yield < 1.0F ? 1.0F / meldrite$yield : null);
        }
        return original.call(state, loot);
    }

    @WrapOperation(method = "finalizeExplosion", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 1)
    private boolean meldrite$ignite(Level world, BlockPos pos, BlockState fire, Operation<Boolean> original) {
        return NativeIgnitionEvents.allow(world, pos, BlockIgniteEvent.IgniteCause.EXPLOSION,
                source, source == null ? BlockPos.containing(x, y, z) : null)
                && original.call(world, pos, fire);
    }
}
