package dev.meldrite.v1201.hook;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.spongepowered.asm.mixin.Mixin;

/** Preserves world-generation region insertion without dispatching server plugin spawn events. */
@Mixin(WorldGenRegion.class)
public abstract class ChunkRegionSpawnReasonMixin {
    public boolean addFreshEntity(Entity entity, CreatureSpawnEvent.SpawnReason reason) {
        return ((WorldGenRegion) (Object) this).addFreshEntity(entity);
    }
}
