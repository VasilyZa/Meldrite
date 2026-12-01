package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeNearbyPlayerSource;
import dev.meldrite.v1201.compat.NativePlayerDistanceAccess;
import net.minecraft.server.level.ChunkTracker;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
public abstract class NearbyPlayerDistanceMixin extends ChunkTracker implements NativeNearbyPlayerSource {
    protected NearbyPlayerDistanceMixin(int levels, int expected, int queue) { super(levels, expected, queue); }
    @Shadow public abstract void updateViewDistance(int radius);
    @Shadow public abstract void runAllUpdates();
    @Inject(method = "<init>", at = @At("RETURN"))
    private void meldrite$bind(DistanceManager manager, int maximum, CallbackInfo ci) {
        ((NativePlayerDistanceAccess) manager).meldrite$bindNearbySource(this);
    }
    @Override public void meldrite$setRadius(int radius) { updateViewDistance(radius); }
    @Override public void meldrite$source(long chunk, int level) { update(chunk, level, false); }
    @Override public void meldrite$flushSources() { runAllUpdates(); }
    @Override public int meldrite$sourceLevel(long chunk) { return getLevel(chunk); }
}
