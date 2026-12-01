package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Guardian;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Guardian.class)
public interface GuardianEntityPaperAccessMixin {
    @Invoker("setActiveAttackTarget") void meldrite$setBeamTarget(int entityId);
}
