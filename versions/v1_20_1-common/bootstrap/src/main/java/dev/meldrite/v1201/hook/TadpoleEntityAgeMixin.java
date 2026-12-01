package dev.meldrite.v1201.hook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeAgeableState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.frog.Tadpole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Tadpole.class)
public abstract class TadpoleEntityAgeMixin implements NativeAgeableState {
    @Unique private boolean meldrite$ageLocked;
    @Override public boolean meldrite$isAgeLocked() { return meldrite$ageLocked; }
    @Override public void meldrite$setAgeLocked(boolean lock) { meldrite$ageLocked = lock; }
    @WrapOperation(method = {"aiStep", "ageUp(I)V"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/frog/Tadpole;setAge(I)V"))
    private void meldrite$preventGrowth(Tadpole entity, int age, Operation<Void> original) { if (!meldrite$ageLocked) original.call(entity, age); }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL")) private void meldrite$write(CompoundTag nbt, CallbackInfo ci) { if (meldrite$ageLocked) nbt.putBoolean("AgeLocked", true); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL")) private void meldrite$read(CompoundTag nbt, CallbackInfo ci) { meldrite$ageLocked = nbt.getBoolean("AgeLocked"); }
    @Inject(method = "saveToBucketTag", at = @At("TAIL")) private void meldrite$writeBucket(net.minecraft.world.item.ItemStack stack, CallbackInfo ci) { if (meldrite$ageLocked) stack.getOrCreateTag().putBoolean("AgeLocked", true); }
    @Inject(method = "loadFromBucketTag", at = @At("TAIL")) private void meldrite$readBucket(CompoundTag nbt, CallbackInfo ci) { meldrite$ageLocked = nbt.getBoolean("AgeLocked"); }
}
