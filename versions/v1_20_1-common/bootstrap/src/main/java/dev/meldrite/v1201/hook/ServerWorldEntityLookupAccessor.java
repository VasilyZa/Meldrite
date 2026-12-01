package dev.meldrite.v1201.hook;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.LevelEntityGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerLevel.class)
public interface ServerWorldEntityLookupAccessor {
    @Invoker("getEntities") LevelEntityGetter<Entity> meldrite$entityLookup();
}
