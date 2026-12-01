package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeLimitedRegionFullChunkAccess;
import dev.meldrite.v1201.compat.NativeLimitedRegionStorage;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class LevelChunkLimitedRegionEntitiesMixin implements NativeLimitedRegionFullChunkAccess {
    @Unique private volatile NativeLimitedRegionStorage.Handoff meldrite$entityHandoff;

    @Override public void meldrite$bindEntityHandoff(NativeLimitedRegionStorage.Handoff handoff) {
        if (meldrite$entityHandoff != null && meldrite$entityHandoff != handoff) {
            throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_REBOUND");
        }
        meldrite$entityHandoff = java.util.Objects.requireNonNull(handoff, "handoff");
    }

    @Override public void meldrite$requireEntityHandoffComplete() {
        if (meldrite$entityHandoff != null) meldrite$entityHandoff.requireDelivered();
    }

    @Inject(method = "runPostLoad", at = @At("RETURN"), require = 1)
    private void meldrite$releaseCompletedHandoff(CallbackInfo callback) {
        if (meldrite$entityHandoff != null) {
            meldrite$entityHandoff.requireDelivered();
            meldrite$entityHandoff = null;
        }
    }
}
