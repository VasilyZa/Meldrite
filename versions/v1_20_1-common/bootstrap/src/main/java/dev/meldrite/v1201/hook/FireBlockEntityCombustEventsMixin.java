package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityPhysiologyEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BaseFireBlock.class)
public abstract class FireBlockEntityCombustEventsMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;setSecondsOnFire(I)V"), require = 1, allow = 1)
    private void meldrite$combust(Entity entity, int seconds, Operation<Void> original,
                                  @Local(argsOnly = true) BlockPos position) {
        NativeEntityPhysiologyEvents.combustByBlock(entity, position, seconds,
                amount -> original.call(entity, amount));
    }
}
