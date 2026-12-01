package org.bukkit.craftbukkit.v1_20_R1.inventory;

import dev.meldrite.v1201.compat.NativeMerchantAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

public class CraftMerchantCustom extends CraftMerchant {
    public CraftMerchantCustom(String title) { this(new MinecraftMerchant(org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(java.util.Objects.requireNonNull(title))[0])); }
    public CraftMerchantCustom(net.kyori.adventure.text.Component title) {
        this(new MinecraftMerchant(Component.Serializer.fromJson(net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serialize(java.util.Objects.requireNonNull(title)))));
    }
    private CraftMerchantCustom(MinecraftMerchant merchant) { super(merchant); merchant.craftMerchant = this; }
    @Override public MinecraftMerchant getMerchant() { return (MinecraftMerchant) merchant; }

    public static class MinecraftMerchant implements Merchant, NativeMerchantAccess {
        private final Component title;
        private final MerchantOffers offers = new MerchantOffers();
        private Player customer;
        private int experience;
        private CraftMerchantCustom craftMerchant;
        public MinecraftMerchant(String title) { this(org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(title)[0]); }
        public MinecraftMerchant(net.kyori.adventure.text.Component title) { this(Component.Serializer.fromJson(net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serialize(title))); }
        private MinecraftMerchant(Component title) { this.title = java.util.Objects.requireNonNull(title, "title"); }
        public Component getTitle() { return title; }
        public Component getScoreboardDisplayName() { return title; }
        @Override public CraftMerchantCustom getCraftMerchant() { return craftMerchant; }
        @Override public void setTradingPlayer(Player customer) { this.customer = customer; }
        @Override public Player getTradingPlayer() { return customer; }
        @Override public MerchantOffers getOffers() { return offers; }
        @Override public void overrideOffers(MerchantOffers offers) { var copy = java.util.List.copyOf(offers); this.offers.clear(); this.offers.addAll(copy); }
        @Override public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
            if (customer != null && !customer.level().isClientSide && offer.shouldRewardExp()) {
                customer.level().addFreshEntity(new ExperienceOrb(customer.level(), customer.getX(), customer.getY(), customer.getZ(), offer.getXp()));
            }
        }
        // Custom merchants have no entity animation or ambient trade sound to update.
        @Override public void notifyTradeUpdated(ItemStack item) { }
        @Override public int getVillagerXp() { return experience; }
        @Override public void overrideXp(int experience) { this.experience = experience; }
        @Override public boolean showProgressBar() { return false; }
        @Override public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }
        @Override public boolean isClientSide() { return false; }
    }
}
