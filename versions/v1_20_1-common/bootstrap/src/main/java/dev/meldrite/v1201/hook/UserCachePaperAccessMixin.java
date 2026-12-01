package dev.meldrite.v1201.hook;

import java.util.Map;
import net.minecraft.server.players.GameProfileCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameProfileCache.class)
public interface UserCachePaperAccessMixin {
    @Accessor("profilesByName") Map<String, ?> meldrite$profilesByName();
    @Invoker("getNextOperation") long meldrite$nextProfileAccess();
}
