package dev.meldrite.v1201.hook;
import dev.meldrite.v1201.compat.NativeEndermiteState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.Endermite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Endermite.class)
public abstract class EndermiteEntityPaperMixin implements NativeEndermiteState {
    @Unique private boolean meldrite$playerSpawned;
    @Override public boolean meldrite$isPlayerSpawned() { return meldrite$playerSpawned; }
    @Override public void meldrite$playerSpawned(boolean value) { meldrite$playerSpawned = value; }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL")) private void meldrite$write(CompoundTag nbt, CallbackInfo ci) { if (meldrite$playerSpawned) nbt.putBoolean("PlayerSpawned", true); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL")) private void meldrite$read(CompoundTag nbt, CallbackInfo ci) { meldrite$playerSpawned = nbt.getBoolean("PlayerSpawned"); }
}
