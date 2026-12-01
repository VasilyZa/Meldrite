package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeBlockStateCacheAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mirrors Paper's MC-Utils/Starlight state caches and applies mutations to native queries. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStatePaperCacheMixin implements NativeBlockStateCacheAccess {
    @Shadow protected BlockBehaviour.BlockStateBase.Cache cache;
    @Shadow public abstract boolean canOcclude();
    @Shadow public abstract boolean useShapeForLightOcclusion();

    protected boolean conditionallyFullOpaque;
    protected int opacityIfCached = -1;
    protected boolean shapeExceedsCube = true;
    // Paper's two-bit classification: empty, full cube, unknown, special.
    private long blockCollisionBehavior = 3;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void meldrite$initializeLightShape(CallbackInfo callback) {
        conditionallyFullOpaque = canOcclude() && useShapeForLightOcclusion();
    }

    @Inject(method = "initCache", at = @At("RETURN"))
    private void meldrite$rebuildPaperCaches(CallbackInfo callback) {
        shapeExceedsCube = cache == null || cache.largeCollisionShape;
        opacityIfCached = cache == null || conditionallyFullOpaque ? -1 : cache.lightBlock;
        BlockState state = (BlockState) (Object) this;
        if (shapeExceedsCube || state.is(Blocks.MOVING_PISTON)) {
            blockCollisionBehavior = 3;
        } else {
            // The two-argument native query returns the shape already computed by Cache.
            // Its original initialization supplies EmptyBlockGetter and an empty context.
            var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (shape.isEmpty()) {
                blockCollisionBehavior = 0;
            } else {
                var boxes = shape.optimize().toAabbs();
                blockCollisionBehavior = boxes.size() == 1 && boxes.get(0).equals(new AABB(0, 0, 0, 1, 1, 1)) ? 1 : 2;
            }
        }
    }

    @Inject(method = "getLightBlock", at = @At("HEAD"), cancellable = true)
    private void meldrite$cachedOpacity(BlockGetter world, BlockPos position, CallbackInfoReturnable<Integer> callback) {
        if (opacityIfCached >= 0) callback.setReturnValue(opacityIfCached);
    }

    @Inject(method = "hasLargeCollisionShape", at = @At("HEAD"), cancellable = true)
    private void meldrite$cachedCollisionBounds(CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(shapeExceedsCube);
    }

    @Override public boolean isConditionallyFullOpaque() { return conditionallyFullOpaque; }
    @Override public int getOpacityIfCached() { return opacityIfCached; }
    @Override public boolean shapeExceedsCube() { return shapeExceedsCube; }
    @Override public final long getBlockCollisionBehavior() { return blockCollisionBehavior; }
}
