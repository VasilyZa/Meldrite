package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeBellEvents;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BellBlockEntity.class)
public abstract class BellResonateEventsMixin {
    @WrapOperation(method = "makeRaidersGlow", at = @At(value = "INVOKE",
            target = "Ljava/util/stream/Stream;forEach(Ljava/util/function/Consumer;)V", remap = false), require = 1)
    private static void meldrite$resonate(Stream<LivingEntity> entities, Consumer<? super LivingEntity> consumer,
            Operation<Void> original, @Local(argsOnly = true) Level world, @Local(argsOnly = true) BlockPos pos) {
        original.call(NativeBellEvents.resonate(world, pos, entities), consumer);
    }
}
