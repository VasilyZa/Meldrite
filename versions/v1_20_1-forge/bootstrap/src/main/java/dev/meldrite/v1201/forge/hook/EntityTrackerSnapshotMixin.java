package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.perf.TrackingSnapshotSource;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** Keep Forge's dynamic passenger ranges in the original per-viewer evaluation. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class EntityTrackerSnapshotMixin implements TrackingSnapshotSource {
    @Override
    public boolean meldrite$canSnapshotTrackingRange() {
        Entity entity = meldrite$trackedEntity();
        // A custom server can also override tracking-distance scaling with live behavior.
        return entity.level().getServer().getClass() == DedicatedServer.class
                && !entity.getIndirectPassengers().iterator().hasNext();
    }
}
