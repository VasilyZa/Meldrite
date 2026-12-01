package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.VehicleLootState;
import dev.meldrite.v1201.compat.VehicleLootStateAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RandomizableContainerBlockEntity.class)
public abstract class ContainerLootStateMixin implements VehicleLootStateAccess {
    @Unique private final VehicleLootState meldrite$lootState = new VehicleLootState();
    @Unique private boolean meldrite$generating;
    @Override public VehicleLootState meldrite$lootState() { return meldrite$lootState; }
    @Inject(method = "trySaveLootTable", at = @At("HEAD"))
    private void meldrite$write(CompoundTag nbt, CallbackInfoReturnable<Boolean> callback) { meldrite$lootState.write(nbt); }
    @Inject(method = "tryLoadLootTable", at = @At("HEAD"))
    private void meldrite$read(CompoundTag nbt, CallbackInfoReturnable<Boolean> callback) { meldrite$lootState.read(nbt); }
    @Inject(method = "unpackLootTable", at = @At("HEAD"))
    private void meldrite$start(Player player, CallbackInfo callback) {
        meldrite$generating = ((RandomizableContainerBlockEntity) (Object) this).lootTable != null;
    }
    @Inject(method = "unpackLootTable", at = @At("RETURN"))
    private void meldrite$filled(Player player, CallbackInfo callback) {
        if (meldrite$generating && ((RandomizableContainerBlockEntity) (Object) this).lootTable == null) {
            meldrite$lootState.markFilled();
            if (player != null) meldrite$lootState.setHasPlayerLooted(player.getUUID(), true);
        }
        meldrite$generating = false;
    }
}
