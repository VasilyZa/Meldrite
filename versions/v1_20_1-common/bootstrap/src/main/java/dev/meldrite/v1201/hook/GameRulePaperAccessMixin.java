package dev.meldrite.v1201.hook;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRules.Value.class)
public interface GameRulePaperAccessMixin {
    @Invoker("deserialize") void meldrite$deserialize(String value);
    @Invoker("onChanged") void meldrite$changed(MinecraftServer server);
}
