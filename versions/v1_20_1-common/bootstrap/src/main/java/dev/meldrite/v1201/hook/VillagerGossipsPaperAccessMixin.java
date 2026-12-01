package dev.meldrite.v1201.hook;

import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.ai.gossip.GossipContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GossipContainer.class)
public interface VillagerGossipsPaperAccessMixin {
    @Accessor("gossips") Map<UUID, ?> meldrite$reputations();
}
