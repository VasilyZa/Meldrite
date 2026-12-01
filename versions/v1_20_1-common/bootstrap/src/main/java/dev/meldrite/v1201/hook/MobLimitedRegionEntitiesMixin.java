package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Mob.class)
public abstract class MobLimitedRegionEntitiesMixin {
    @WrapMethod(method = "dropLeash", require = 1)
    private void meldrite$isolateGenerationLeash(boolean broadcast, boolean drop, Operation<Void> original) {
        Mob entity = (Mob) (Object) this;
        if (NativeLimitedRegionEntities.guardMutation(entity)) {
            NativeLimitedRegionEntities.guardRelation(entity, entity.getLeashHolder());
            original.call(false, false);
        } else {
            original.call(broadcast, drop);
        }
    }
}
