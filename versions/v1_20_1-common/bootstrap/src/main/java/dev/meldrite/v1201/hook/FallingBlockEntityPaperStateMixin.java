package dev.meldrite.v1201.hook;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockEntityPaperStateMixin implements dev.meldrite.v1201.compat.FallingBlockNativeAccess {
    @Unique private boolean meldrite$autoExpire = true;
    @Override public boolean meldrite$doesAutoExpire() { return meldrite$autoExpire; }
    @Override public void meldrite$setAutoExpire(boolean value) { meldrite$autoExpire = value; }
    @Accessor("cancelDrop") public abstract boolean meldrite$getCancelDrop();
    @Accessor("cancelDrop") public abstract void meldrite$setCancelDrop(boolean value);
    @Override @Accessor("hurtEntities") public abstract boolean meldrite$getHurtEntities();
    @Override @Accessor("hurtEntities") public abstract void meldrite$setHurtEntities(boolean value);
    @Override @Accessor("fallDamageMax") public abstract int meldrite$getMaxDamage();
    @Override @Accessor("fallDamageMax") public abstract void meldrite$setMaxDamage(int value);
    @Override @Accessor("fallDamagePerDistance") public abstract float meldrite$getDamagePerBlock();
    @Override @Accessor("fallDamagePerDistance") public abstract void meldrite$setDamagePerBlock(float value);
    @Override @Accessor("blockState") public abstract net.minecraft.world.level.block.state.BlockState meldrite$getBlock();
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo ci) { if (!meldrite$autoExpire) nbt.putBoolean("Paper.AutoExpire", false); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo ci) { if (nbt.contains("Paper.AutoExpire")) meldrite$autoExpire = nbt.getBoolean("Paper.AutoExpire"); }
}
