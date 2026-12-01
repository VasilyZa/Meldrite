package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.network.chat.Component;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.GameRules;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.advancement.CraftAdvancement;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementEventsMixin {
    @Shadow private ServerPlayer player;

    @WrapOperation(method = "award", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/advancements/AdvancementRewards;grant(Lnet/minecraft/server/level/ServerPlayer;)V"), require = 1)
    private void meldrite$completed(AdvancementRewards rewards, ServerPlayer recipient, Operation<Void> original,
            @Local(argsOnly = true) Advancement advancement,
            @Share("meldrite$announcement") LocalRef<PlayerAdvancementDoneEvent> announcement) {
        original.call(rewards, recipient);
        if (!NativeEntityExtensions.eventsAvailable()
                || PlayerAdvancementDoneEvent.getHandlerList().getRegisteredListeners().length == 0) return;
        NativeEntityExtensions.requireThread(recipient);
        var display = advancement.getDisplay();
        Component message = display != null && display.shouldAnnounceChat()
                && recipient.level().getGameRules().getBoolean(GameRules.RULE_ANNOUNCE_ADVANCEMENTS)
                ? Component.translatable("chat.type.advancement." + display.getFrame().getName(),
                        recipient.getDisplayName(), advancement.getChatComponent()) : null;
        var event = new PlayerAdvancementDoneEvent(
                (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(recipient), new CraftAdvancement(advancement),
                message == null ? null : GsonComponentSerializer.gson().deserialize(Component.Serializer.toJson(message)));
        announcement.set(event);
        Bukkit.getPluginManager().callEvent(event);
    }

    @WrapOperation(method = "award", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"), require = 1)
    private void meldrite$announcement(PlayerList players, Component message, boolean overlay, Operation<Void> original,
            @Share("meldrite$announcement") LocalRef<PlayerAdvancementDoneEvent> announcement,
            @Share("meldrite$announced") LocalBooleanRef announced) {
        var event = announcement.get();
        if (event == null) {
            original.call(players, message, overlay);
            return;
        }
        announced.set(true);
        if (event.message() != null) {
            original.call(players, Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(event.message())), overlay);
        }
    }

    @Inject(method = "award", at = @At("RETURN"), require = 1)
    private void meldrite$additionalAnnouncement(Advancement advancement, String criterion, CallbackInfoReturnable<Boolean> callback,
            @Share("meldrite$announcement") LocalRef<PlayerAdvancementDoneEvent> announcement,
            @Share("meldrite$announced") LocalBooleanRef announced) {
        var event = announcement.get();
        // Paper permits a listener to supply a message for hidden or silent advancements.
        if (event != null && !announced.get() && event.message() != null) {
            player.server.getPlayerList().broadcastSystemMessage(
                    Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(event.message())), false);
        }
    }
}
