package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ThrownPotion.class)
public interface PotionEntityPaperAccessMixin {
    @Invoker("onHit")
    void meldrite$onCollision(HitResult result);
}
