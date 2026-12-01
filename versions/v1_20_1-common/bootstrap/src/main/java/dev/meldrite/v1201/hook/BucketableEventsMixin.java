package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeBucketEntityEvents;
import java.util.Optional;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Bucketable.class)
public interface BucketableEventsMixin {
    @WrapMethod(method = "bucketMobPickup", require = 1)
    private static Optional<InteractionResult> meldrite$bucketEntity(Player player, InteractionHand hand,
            LivingEntity entity, Operation<Optional<InteractionResult>> original) {
        return NativeBucketEntityEvents.pickup(player, hand, entity, original);
    }

    @WrapOperation(method = "bucketMobPickup", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"),
            require = 1, allow = 1)
    private static void meldrite$deferPickupSound(LivingEntity entity, SoundEvent sound, float volume, float pitch,
            Operation<Void> original) {
        NativeBucketEntityEvents.sound(entity, sound, volume, pitch, original);
    }

    @Inject(method = "bucketMobPickup", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/animal/Bucketable;saveToBucketTag(Lnet/minecraft/world/item/ItemStack;)V",
            shift = At.Shift.AFTER), cancellable = true, require = 1, allow = 1)
    private static void meldrite$prepareBucket(Player player, InteractionHand hand, LivingEntity entity,
            CallbackInfoReturnable<Optional<InteractionResult>> cir, @Local(ordinal = 1) LocalRef<ItemStack> bucket) {
        ItemStack selected = NativeBucketEntityEvents.prepare(entity, bucket.get());
        if (selected == null) cir.setReturnValue(Optional.of(InteractionResult.FAIL));
        else bucket.set(selected);
    }
}
