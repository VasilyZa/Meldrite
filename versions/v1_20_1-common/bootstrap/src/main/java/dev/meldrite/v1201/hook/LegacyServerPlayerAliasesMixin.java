package dev.meldrite.v1201.hook;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stable ServerPlayer entry points shared by the supported 1.20.1 plugin branches. */
@Mixin(ServerPlayer.class)
public abstract class LegacyServerPlayerAliasesMixin implements dev.meldrite.v1201.compat.PaperPlayerNameAccess {
    public ServerGamePacketListenerImpl b;
    public ServerGamePacketListenerImpl f;
    public ServerGamePacketListenerImpl g;
    public volatile Component listName;
    public volatile String displayName;
    public volatile net.kyori.adventure.text.Component adventure$displayName;
    @Inject(method = "<init>", at = @At("TAIL"))
    private void meldrite$initialDisplayName(org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback) {
        displayName = ((ServerPlayer) (Object) this).getGameProfile().getName();
        adventure$displayName = net.kyori.adventure.text.Component.text(displayName);
    }
    @Override public net.kyori.adventure.text.Component meldrite$getDisplayName() {
        return adventure$displayName == null ? net.kyori.adventure.text.Component.text(((ServerPlayer) (Object) this).getGameProfile().getName()) : adventure$displayName;
    }
    @Override public void meldrite$setDisplayName(net.kyori.adventure.text.Component name, String legacy) {
        adventure$displayName = name;
        displayName = legacy == null ? net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(name) : legacy;
    }
    @Override public void meldrite$setPlayerListName(Component name) { listName = name; }
    @Override public Names meldrite$names() { return new Names(adventure$displayName, displayName, listName); }
    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void meldrite$copyPlayerNames(ServerPlayer previous, boolean alive,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback) {
        var names = ((dev.meldrite.v1201.compat.PaperPlayerNameAccess) previous).meldrite$names();
        adventure$displayName = names.display();
        displayName = names.legacyDisplay();
        listName = names.list();
    }

    @Inject(method = "getTabListDisplayName", at = @At("HEAD"), cancellable = true)
    private void meldrite$legacyListName(CallbackInfoReturnable<Component> callback) {
        if (listName != null) callback.setReturnValue(listName);
    }

    public ServerLevel y() {
        return ((ServerPlayer) (Object) this).serverLevel();
    }

    public ServerLevel z() {
        return ((ServerPlayer) (Object) this).serverLevel();
    }

    public ServerLevel A() {
        return ((ServerPlayer) (Object) this).serverLevel();
    }

    /** Modern Mojang-mapped name for the player's server level. */
    public ServerLevel level() {
        return ((ServerPlayer) (Object) this).serverLevel();
    }

    public PlayerAdvancements Q() {
        return ((ServerPlayer) (Object) this).getAdvancements();
    }

    public PlayerAdvancements R() {
        return ((ServerPlayer) (Object) this).getAdvancements();
    }

    public PlayerAdvancements S() {
        return ((ServerPlayer) (Object) this).getAdvancements();
    }

    public PlayerAdvancements U() {
        return ((ServerPlayer) (Object) this).getAdvancements();
    }

    public GameProfile gh() {
        return ((ServerPlayer) (Object) this).getGameProfile();
    }

    public GameProfile gz() {
        return ((ServerPlayer) (Object) this).getGameProfile();
    }

    public GameProfile gr() {
        return ((ServerPlayer) (Object) this).getGameProfile();
    }

    public GameProfile gb() {
        return ((ServerPlayer) (Object) this).getGameProfile();
    }

    public Inventory gj() {
        return ((ServerPlayer) (Object) this).getInventory();
    }

    public Inventory gc() {
        return ((ServerPlayer) (Object) this).getInventory();
    }

    public Inventory gs() {
        return ((ServerPlayer) (Object) this).getInventory();
    }

    public ItemStack a(EquipmentSlot slot) {
        return ((ServerPlayer) (Object) this).getItemBySlot(slot);
    }

    public ItemStack b(EquipmentSlot slot) {
        return ((ServerPlayer) (Object) this).getItemBySlot(slot);
    }

    /** Legacy Paper/NMS teleport shape; native 1.20.1 performs the actual transfer. */
    public boolean teleportTo(ServerLevel world, double x, double y, double z,
            java.util.Set<RelativeMovement> flags, float yaw, float pitch, boolean resetCamera,
            org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        return ((ServerPlayer) (Object) this).teleportTo(world, x, y, z, flags, yaw, pitch);
    }
}
