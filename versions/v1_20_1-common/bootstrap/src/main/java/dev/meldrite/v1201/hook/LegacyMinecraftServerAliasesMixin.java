package dev.meldrite.v1201.hook;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

/** Short MinecraftServer entry points used by older CraftBukkit adapters. */
@Mixin(MinecraftServer.class)
public abstract class LegacyMinecraftServerAliasesMixin {
    public Iterable<ServerLevel> E() {
        return ((MinecraftServer) (Object) this).getAllLevels();
    }

    public ServerLevel F() {
        return ((MinecraftServer) (Object) this).overworld();
    }

    public ServerAdvancementManager ax() {
        return ((MinecraftServer) (Object) this).getAdvancements();
    }

    public ServerAdvancementManager ay() {
        return ((MinecraftServer) (Object) this).getAdvancements();
    }
}
