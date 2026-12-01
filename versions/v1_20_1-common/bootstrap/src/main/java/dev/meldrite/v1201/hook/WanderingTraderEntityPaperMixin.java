package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeTraderState;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WanderingTrader.class)
public abstract class WanderingTraderEntityPaperMixin implements NativeTraderState {
    @Unique private boolean meldrite$drinkPotion = true;
    @Unique private boolean meldrite$drinkMilk = true;
    @Override public boolean meldrite$canDrinkPotion() { return meldrite$drinkPotion; }
    @Override public void meldrite$canDrinkPotion(boolean value) { meldrite$drinkPotion = value; }
    @Override public boolean meldrite$canDrinkMilk() { return meldrite$drinkMilk; }
    @Override public void meldrite$canDrinkMilk(boolean value) { meldrite$drinkMilk = value; }
    // Synthetic names differ between Loom's Mojmap jar and Forge's recompiled Mojmap/SRG jars.
    @Inject(method = "name=/^(?:method_18068|lambda\\$registerGoals\\$0|m_289161_)$/", at = @At("HEAD"), cancellable = true, remap = false)
    private void meldrite$disablePotion(WanderingTrader trader, CallbackInfoReturnable<Boolean> cir) { if (!meldrite$drinkPotion) cir.setReturnValue(false); }
    @Inject(method = "name=/^(?:method_18067|lambda\\$registerGoals\\$1|m_289162_)$/", at = @At("HEAD"), cancellable = true, remap = false)
    private void meldrite$disableMilk(WanderingTrader trader, CallbackInfoReturnable<Boolean> cir) { if (!meldrite$drinkMilk) cir.setReturnValue(false); }
}
