package dev.meldrite.v1201.hook;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerPaperAccessMixin {
    @Accessor("services") Services meldrite$apiServices();
    @Accessor("levels") java.util.Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, net.minecraft.server.level.ServerLevel> meldrite$levels();
    @Accessor("executor") java.util.concurrent.Executor meldrite$worldExecutor();
    @Accessor("storageSource") net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess meldrite$storage();
}
