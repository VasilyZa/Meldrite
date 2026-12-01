package dev.meldrite.v1201.hook;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ServerPlayer.class)
public interface ServerPlayerCombatAccessMixin {
    @Accessor("spawnInvulnerableTime") void meldrite$setJoinInvulnerabilityTicks(int ticks);
}
