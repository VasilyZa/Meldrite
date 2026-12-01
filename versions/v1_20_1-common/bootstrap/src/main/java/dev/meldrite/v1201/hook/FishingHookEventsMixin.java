package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeFishingEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.FishingHook;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public abstract class FishingHookEventsMixin implements NativeFishingEvents.HookAccess {
    @Unique private boolean meldrite$fishingSubmitted;

    @Override public boolean meldrite$fishingSubmitted() { return meldrite$fishingSubmitted; }
    @Override public void meldrite$fishingSubmitted(boolean submitted) { meldrite$fishingSubmitted = submitted; }

    @WrapMethod(method = "tick", require = 1)
    private void meldrite$tick(Operation<Void> original) {
        NativeFishingEvents.tick((FishingHook) (Object) this, () -> original.call());
    }

    @Inject(method = "catchingFish", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"),
            cancellable = true, require = 1)
    private void meldrite$bite(BlockPos pos, CallbackInfo ci) {
        if (!NativeFishingEvents.bite((FishingHook) (Object) this)) ci.cancel();
    }

    @Inject(method = "catchingFish", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 0,
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;timeUntilLured:I"), require = 1)
    private void meldrite$failedAttempt(BlockPos pos, CallbackInfo ci) {
        NativeFishingEvents.failedAttempt((FishingHook) (Object) this);
    }

    @Inject(method = "updateOwnerInfo", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$preserveReplacement(FishingHook replacement, CallbackInfo ci) {
        if (replacement == null && !NativeFishingEvents.mayClearOwner((FishingHook) (Object) this)) ci.cancel();
    }
}
