package dev.meldrite.v1201.hook;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantOffer.class)
public interface TradeOfferAccess {
    @Mutable @Accessor("baseCostA") void meldrite$setFirstBuyItem(ItemStack item);
    @Mutable @Accessor("costB") void meldrite$setSecondBuyItem(ItemStack item);
    @Accessor("uses") void meldrite$setUses(int uses);
    @Mutable @Accessor("maxUses") void meldrite$setMaxUses(int uses);
    @Accessor("rewardExp") void meldrite$setRewardingPlayerExperience(boolean reward);
    @Accessor("demand") void meldrite$setDemandBonus(int demand);
    @Accessor("priceMultiplier") void meldrite$setPriceMultiplier(float multiplier);
    @Accessor("xp") void meldrite$setMerchantExperience(int experience);
}
