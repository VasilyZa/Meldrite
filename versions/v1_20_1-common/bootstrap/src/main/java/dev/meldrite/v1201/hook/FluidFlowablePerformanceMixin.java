package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.perf.FluidPassageCache;
import dev.meldrite.v1201.perf.PerformanceSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import dev.meldrite.v1201.perf.FluidStateTransitionCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the original shape calculation and virtual fluid/default-state calls. */
@Mixin(value = FlowingFluid.class, priority = 900)
public abstract class FluidFlowablePerformanceMixin {
    @Unique
    private static final ThreadLocal<?> meldrite$uncachedPassage = new ThreadLocal<>();
    // Separate fluid instances also keep results contributed by other mixins apart.
    @Unique
    private ThreadLocal<FluidPassageCache<BlockState>> meldrite$passages;
    @Unique
    private ThreadLocal<FluidStateTransitionCache<FluidState>> meldrite$transitions;

    // Mixin's inferred initializer range can omit the first of adjacent field
    // initializers. Explicit constructor injection initializes both caches.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void meldrite$initializeCaches(CallbackInfo ci) {
        meldrite$passages = ThreadLocal.withInitial(FluidPassageCache::new);
        meldrite$transitions = ThreadLocal.withInitial(FluidStateTransitionCache::new);
    }

    @WrapMethod(method = "canPassThroughWall")
    private boolean meldrite$cachedPassage(Direction face, BlockGetter world, BlockPos pos,
                                          BlockState state, BlockPos fromPos, BlockState fromState,
                                          Operation<Boolean> original) {
        if (!PerformanceSettings.FLUID || state.getBlock().hasDynamicShape() || fromState.getBlock().hasDynamicShape()) {
            return original.call(face, world, pos, state, fromPos, fromState);
        }
        FluidPassageCache<BlockState> cache = meldrite$passages.get();
        int cached = cache.get(state, fromState, face.ordinal());
        if (cached != FluidPassageCache.MISS) {
            return cached != 0;
        }
        boolean result = original.call(face, world, pos, state, fromPos, fromState);
        cache.put(state, fromState, face.ordinal(), result);
        return result;
    }

    // The original method already treats a null table as its live shape path.
    // Only this exact vanilla field is replaced: another implementation (such as
    // Lithium's) without it still runs through the wrapping method above.
    @WrapOperation(method = "canPassThroughWall", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/material/FlowingFluid;OCCLUSION_CACHE:Ljava/lang/ThreadLocal;"), require = 0)
    private ThreadLocal<?> meldrite$skipVanillaLru(Operation<ThreadLocal<?>> original) {
        return PerformanceSettings.FLUID ? meldrite$uncachedPassage : original.call();
    }

    @WrapOperation(method = {"getFlowing(IZ)Lnet/minecraft/world/level/material/FluidState;",
            "getSource(Z)Lnet/minecraft/world/level/material/FluidState;"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FluidState;setValue(Lnet/minecraft/world/level/block/state/properties/Property;Ljava/lang/Comparable;)Ljava/lang/Object;"))
    private Object meldrite$cachedTransition(FluidState state, Property<?> property,
                                            Comparable<?> value, Operation<Object> original) {
        if (!PerformanceSettings.FLUID) return original.call(state, property, value);
        int transition = meldrite$transition(property, value);
        if (transition < 0) {
            return original.call(state, property, value);
        }
        FluidStateTransitionCache<FluidState> cache = meldrite$transitions.get();
        FluidState cached = cache.get(state, transition);
        if (cached != null) {
            return cached;
        }
        Object result = original.call(state, property, value);
        if (result instanceof FluidState fluidState) {
            cache.put(state, transition, fluidState);
        }
        return result;
    }

    @Unique
    private static int meldrite$transition(Property<?> property, Comparable<?> value) {
        if (property == FlowingFluid.FALLING && value instanceof Boolean falling) {
            return falling ? 1 : 0;
        }
        if (property == FlowingFluid.LEVEL && value instanceof Integer level && level >= 1 && level <= 8) {
            return level + 1;
        }
        // Invalid values and any properties introduced by another mixin retain
        // their original transition and exception behavior, including repeats.
        return -1;
    }
}
