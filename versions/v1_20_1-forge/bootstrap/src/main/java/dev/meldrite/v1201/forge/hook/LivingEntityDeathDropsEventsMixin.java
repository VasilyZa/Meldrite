package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDeathEvents;
import dev.meldrite.v1201.hook.LivingEntityPaperAccessMixin;
import java.util.Collection;
import java.util.function.Consumer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDeathDropsEventsMixin {
    @WrapMethod(method = "dropAllDeathLoot", require = 1)
    private void meldrite$preserveDropCapture(DamageSource source, Operation<Void> original) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!NativeDeathEvents.collecting(entity)) {
            original.call(source);
            return;
        }
        Collection<ItemEntity> previous = entity.captureDrops();
        NativeDeathEvents.experienceFallback(entity, amount -> ForgeEventFactory.getExperienceDrop(entity,
                ((LivingEntityPaperAccessMixin) entity).meldrite$getAttackingPlayer(), amount), true);
        try {
            original.call(source);
        } finally {
            // The native method clears captureDrops on success and can leave it installed on failure.
            entity.captureDrops(previous);
        }
    }

    @WrapOperation(method = "dropAllDeathLoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/common/ForgeHooks;onLivingDrops(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;Ljava/util/Collection;IZ)Z",
            remap = false), require = 1)
    private boolean meldrite$observeLivingDrops(LivingEntity entity, DamageSource source,
                                                Collection<ItemEntity> drops, int looting, boolean recentlyHit,
                                                Operation<Boolean> original) {
        NativeDeathEvents.mergeNativeDrops(entity, drops);
        boolean cancelled = original.call(entity, source, drops, looting, recentlyHit);
        NativeDeathEvents.nativeDropsResult(entity, cancelled);
        return cancelled;
    }

    @WrapOperation(method = "dropAllDeathLoot", at = @At(value = "INVOKE",
            target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V", remap = false), require = 1)
    private void meldrite$deferLivingDrops(Collection<ItemEntity> drops, Consumer<ItemEntity> publisher,
                                          Operation<Void> original) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!NativeDeathEvents.collecting(entity)) {
            original.call(drops, publisher);
            return;
        }
        NativeDeathEvents.itemPublisher(entity, publisher);
        original.call(drops, (Consumer<ItemEntity>) item -> NativeDeathEvents.deferItem(entity, item, publisher));
    }
}
