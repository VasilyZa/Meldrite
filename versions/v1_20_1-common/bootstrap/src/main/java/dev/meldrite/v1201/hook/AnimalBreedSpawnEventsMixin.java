package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeAnimalBreeding;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PersistentEntitySectionManager.class)
public abstract class AnimalBreedSpawnEventsMixin {
    @Inject(method = "addEntity(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z", at = @At("HEAD"),
            cancellable = true, require = 1)
    private void meldrite$beforeAdmission(EntityAccess entity, boolean fromDisk, CallbackInfoReturnable<Boolean> cir) {
        if (!NativeAnimalBreeding.allowInsertion(entity)) cir.setReturnValue(false);
    }

    @Inject(method = "addEntityUuid", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$afterSpawnCallbacks(EntityAccess entity, CallbackInfoReturnable<Boolean> cir) {
        if (!NativeAnimalBreeding.allowInsertion(entity)) cir.setReturnValue(false);
    }
}
