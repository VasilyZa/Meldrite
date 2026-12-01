package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeBeehiveCapacity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the CraftBukkit/Purpur configurable bee capacity to native hives. */
@Mixin(BeehiveBlockEntity.class)
public abstract class BeehiveBlockEntityCapacityMixin implements NativeBeehiveCapacity {
    @Unique private static final String MELDRITE_MAX_BEES_TAG = "Bukkit.MaxEntities";
    @Unique private int meldrite$maxBees = BeehiveBlockEntity.MAX_OCCUPANTS;
    @Unique private static final ThreadLocal<Boolean> MELDRITE_FORCE_RELEASE = new ThreadLocal<>();

    @Override public java.util.List<net.minecraft.world.entity.Entity> meldrite$releaseBees(net.minecraft.server.level.ServerLevel world,
            net.minecraft.world.level.block.state.BlockState state, boolean force) {
        var hive = (BeehiveBlockEntity) (Object) this;
        var previousWorld = hive.getLevel();
        Boolean previousForce = MELDRITE_FORCE_RELEASE.get();
        hive.setLevel(world);
        MELDRITE_FORCE_RELEASE.set(force);
        try {
            return ((BeehiveBlockEntityAccessMixin) (Object) this).meldrite$tryReleaseBee(state, BeehiveBlockEntity.BeeReleaseStatus.BEE_RELEASED);
        } finally {
            hive.setLevel(previousWorld);
            if (previousForce == null) MELDRITE_FORCE_RELEASE.remove(); else MELDRITE_FORCE_RELEASE.set(previousForce);
        }
    }

    @Redirect(method = "releaseOccupant", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isNight()Z"))
    private static boolean meldrite$night(net.minecraft.world.level.Level world) {
        return !Boolean.TRUE.equals(MELDRITE_FORCE_RELEASE.get()) && world.isNight();
    }

    @Redirect(method = "releaseOccupant", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isRaining()Z"))
    private static boolean meldrite$rain(net.minecraft.world.level.Level world) {
        return !Boolean.TRUE.equals(MELDRITE_FORCE_RELEASE.get()) && world.isRaining();
    }

    @Override public int meldrite$getMaxBees() { return meldrite$maxBees; }
    @Override public void meldrite$setMaxBees(int maxBees) {
        if (maxBees < 1) throw new IllegalArgumentException("Beehive capacity must be positive");
        meldrite$maxBees = maxBees;
        ((BeehiveBlockEntity) (Object) this).setChanged();
    }

    @Inject(method = "isFull", at = @At("HEAD"), cancellable = true)
    private void meldrite$isFull(CallbackInfoReturnable<Boolean> callback) {
        if (meldrite$maxBees != BeehiveBlockEntity.MAX_OCCUPANTS) callback.setReturnValue(((BeehiveBlockEntity) (Object) this).getOccupantCount() >= meldrite$maxBees);
    }

    @Inject(method = "addOccupantWithPresetTicks(Lnet/minecraft/world/entity/Entity;ZI)V", at = @At("HEAD"), cancellable = true)
    private void meldrite$capacity(net.minecraft.world.entity.Entity entity, boolean hasNectar, int ticksInHive, CallbackInfo callback) {
        if (meldrite$maxBees != BeehiveBlockEntity.MAX_OCCUPANTS && ((BeehiveBlockEntity) (Object) this).getOccupantCount() >= meldrite$maxBees) callback.cancel();
    }

    @ModifyConstant(method = "addOccupantWithPresetTicks(Lnet/minecraft/world/entity/Entity;ZI)V", constant = @Constant(intValue = 3))
    private int meldrite$nativeCapacity(int vanillaCapacity) { return meldrite$maxBees; }

    @Inject(method = "storeBee", at = @At("HEAD"), cancellable = true)
    private void meldrite$add(CompoundTag entityData, int ticksInHive, boolean hasNectar, CallbackInfo callback) {
        if (meldrite$maxBees != BeehiveBlockEntity.MAX_OCCUPANTS && ((BeehiveBlockEntity) (Object) this).getOccupantCount() >= meldrite$maxBees) callback.cancel();
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo callback) {
        meldrite$maxBees = nbt.contains(MELDRITE_MAX_BEES_TAG, 3) ? Math.max(1, nbt.getInt(MELDRITE_MAX_BEES_TAG)) : BeehiveBlockEntity.MAX_OCCUPANTS;
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo callback) {
        if (meldrite$maxBees != BeehiveBlockEntity.MAX_OCCUPANTS) nbt.putInt(MELDRITE_MAX_BEES_TAG, meldrite$maxBees);
    }
}
