package dev.meldrite.v1201.hook;

import net.minecraft.advancements.AdvancementList;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the live advancement manager used by the Bukkit dynamic-advancement API. */
@Mixin(ServerAdvancementManager.class)
public interface ServerAdvancementLoaderAccessMixin {
    @Accessor("advancements") AdvancementList meldrite$getManager();
}
