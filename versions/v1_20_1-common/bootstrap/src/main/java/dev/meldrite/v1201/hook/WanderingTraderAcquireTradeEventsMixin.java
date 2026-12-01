package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeTradeEvents;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WanderingTrader.class)
public abstract class WanderingTraderAcquireTradeEventsMixin {
    @WrapOperation(method = "updateTrades", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/trading/MerchantOffers;add(Ljava/lang/Object;)Z"), require = 1, allow = 1)
    private boolean meldrite$acquire(MerchantOffers offers, Object offer, Operation<Boolean> original) {
        return NativeTradeEvents.acquire((WanderingTrader) (Object) this, offers, (MerchantOffer) offer, original);
    }
}
