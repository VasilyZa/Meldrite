package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractVillager.class)
public interface MerchantEntityPaperAccessMixin {
    @Accessor("offers") MerchantOffers meldrite$getOffers();
    @Accessor("offers") void meldrite$setOffers(MerchantOffers offers);
    @Invoker("addOffersFromItemListings") void meldrite$fillOffers(MerchantOffers offers, VillagerTrades.ItemListing[] factories, int amount);
}
