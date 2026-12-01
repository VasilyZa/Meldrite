package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import dev.meldrite.v1201.compat.NativeAnvilState;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
public abstract class AnvilScreenHandlerMixin implements NativeAnvilState {
    @Shadow private int repairItemCountCost;
    @Shadow private String itemName;
    @Shadow @Final private DataSlot cost;
    @Unique private int meldrite$maximumRepairCost = 40;
    @Override public String meldrite$getRenameText() { return itemName; }
    @Override public int meldrite$getRepairCostAmount() { return repairItemCountCost; }
    @Override public void meldrite$setRepairCostAmount(int amount) { repairItemCountCost = amount; }
    @Override public int meldrite$getRepairCost() { return cost.get(); }
    @Override public void meldrite$setRepairCost(int cost) { this.cost.set(cost); }
    @Override public int meldrite$getMaximumRepairCost() { return meldrite$maximumRepairCost; }
    @Override public void meldrite$setMaximumRepairCost(int cost) { meldrite$maximumRepairCost = cost; }
    @ModifyConstant(method = "createResult", constant = @Constant(intValue = 40))
    private int meldrite$costLimit(int vanilla) { return meldrite$maximumRepairCost; }
    @ModifyConstant(method = "createResult", constant = @Constant(intValue = 39))
    private int meldrite$renameCostLimit(int vanilla) { return meldrite$maximumRepairCost - 1; }
    @Inject(method = "createResult", at = @At("RETURN"))
    private void meldrite$prepare(CallbackInfo ci) {
        var handler = (AnvilMenu) (Object) this;
        InventoryEventBridge.prepareResult(((ForgingScreenHandlerPaperAccessMixin) this).meldrite$getPlayer(), handler, handler.getResultSlot());
    }
}
