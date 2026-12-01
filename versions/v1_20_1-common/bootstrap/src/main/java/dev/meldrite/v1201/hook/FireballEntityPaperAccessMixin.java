package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.FireballNativeAccess;
import net.minecraft.world.entity.projectile.LargeFireball;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LargeFireball.class)
public interface FireballEntityPaperAccessMixin extends FireballNativeAccess {
    @Override @Accessor("explosionPower") int meldrite$getExplosionPower();
    @Override @Accessor("explosionPower") void meldrite$setExplosionPower(int value);
}
