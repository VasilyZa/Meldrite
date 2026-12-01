package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.VehicleLootState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChestBoat.class)
public abstract class ChestBoatLootStateMixin implements dev.meldrite.v1201.compat.VehicleLootStateAccess {
    @Unique private final VehicleLootState meldrite$lootState = new VehicleLootState();
    @Override public VehicleLootState meldrite$lootState() { return meldrite$lootState; }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo ci) { meldrite$lootState.write(nbt); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo ci) { meldrite$lootState.read(nbt); }
    @Inject(method = "createMenu", at = @At("RETURN"))
    private void meldrite$markFilled(int syncId, net.minecraft.world.entity.player.Inventory inventory,
                                     net.minecraft.world.entity.player.Player player, CallbackInfoReturnable<AbstractContainerMenu> cir) {
        if (cir.getReturnValue() != null && ((ChestBoat) (Object) this).getLootTable() == null) meldrite$lootState.markFilled();
    }
}
