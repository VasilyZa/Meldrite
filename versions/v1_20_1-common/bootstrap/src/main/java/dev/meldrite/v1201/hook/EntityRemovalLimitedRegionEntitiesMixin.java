package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Slime.class, FishingHook.class})
public abstract class EntityRemovalLimitedRegionEntitiesMixin {
    @Inject(method = "remove", at = @At("HEAD"), require = 1)
    private void meldrite$guardGenerationRemovalBeforeSubtypeEffects(Entity.RemovalReason reason, CallbackInfo ci) {
        NativeLimitedRegionEntities.guardRemoval((Entity) (Object) this);
    }
}
