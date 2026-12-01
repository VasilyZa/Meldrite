package dev.meldrite.v1201.hook;

import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DistanceManager.class)
public interface ChunkTicketManagerPaperAccessMixin {
    @Accessor("simulationDistance") int meldrite$simulationDistance();
}
