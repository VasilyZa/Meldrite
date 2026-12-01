package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Player.class)
public interface PlayerDamageTiltPaperAccessMixin {
    @Accessor("hurtDir") void meldrite$setDamageTiltYaw(float yaw);
}
