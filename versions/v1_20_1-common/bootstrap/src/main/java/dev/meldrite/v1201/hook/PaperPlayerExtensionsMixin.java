package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeClientOptionsEvents;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayer.class)
public abstract class PaperPlayerExtensionsMixin implements dev.meldrite.v1201.compat.PaperPlayerAccess {
    @org.spongepowered.asm.mixin.Unique private dev.meldrite.v1201.compat.NativePlayerState meldrite$playerState = new dev.meldrite.v1201.compat.NativePlayerState();
    @org.spongepowered.asm.mixin.Unique private long meldrite$optionsRevision;
    @org.spongepowered.asm.mixin.Unique private boolean meldrite$dispatchingOptions;
    @Override public dev.meldrite.v1201.compat.NativePlayerState meldrite$playerState() { return meldrite$playerState; }
    @org.spongepowered.asm.mixin.injection.Inject(method = "restoreFrom", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
    private void meldrite$copySession(ServerPlayer oldPlayer, boolean alive, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        meldrite$playerState = ((dev.meldrite.v1201.compat.PaperPlayerAccess) oldPlayer).meldrite$playerState();
        ((dev.meldrite.v1201.compat.PaperLivingPickupAccess) (Object) this).meldrite$setPickupOverride(
                ((dev.meldrite.v1201.compat.PaperLivingPickupAccess) oldPlayer).meldrite$getPickupOverride());
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "updateOptions", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
    private void meldrite$clientSettings(net.minecraft.network.protocol.game.ServerboundClientInformationPacket settings, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        meldrite$playerState.locale = settings.language();
        meldrite$playerState.clientViewDistance = settings.viewDistance();
        meldrite$playerState.skinParts = settings.modelCustomisation();
    }

    @WrapMethod(method = "updateOptions", require = 1)
    private void meldrite$clientOptionsEvents(net.minecraft.network.protocol.game.ServerboundClientInformationPacket settings, Operation<Void> original) {
        var player = (ServerPlayer) (Object) this;
        if (meldrite$dispatchingOptions) {
            ++meldrite$optionsRevision;
            original.call(settings);
            return;
        }
        long revision = meldrite$optionsRevision;
        meldrite$dispatchingOptions = true;
        try {
            NativeClientOptionsEvents.dispatch(player, settings, () -> revision == meldrite$optionsRevision && !player.isRemoved());
        } finally {
            meldrite$dispatchingOptions = false;
        }
        if (revision == meldrite$optionsRevision && !player.isRemoved()) {
            ++meldrite$optionsRevision;
            original.call(settings);
        }
    }
    @org.spongepowered.asm.mixin.injection.Inject(method = "readAdditionalSaveData", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
    private void meldrite$readSession(net.minecraft.nbt.CompoundTag nbt, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var bukkit = nbt.getCompound("bukkit"); var paper = nbt.getCompound("Paper");
        meldrite$playerState.playedBefore = !nbt.isEmpty();
        if (bukkit.contains("firstPlayed")) meldrite$playerState.firstPlayed = bukkit.getLong("firstPlayed");
        if (bukkit.contains("lastPlayed")) meldrite$playerState.lastPlayed = bukkit.getLong("lastPlayed");
        if (paper.contains("LastSeen")) meldrite$playerState.lastSeen = paper.getLong("LastSeen");
    }
    @org.spongepowered.asm.mixin.injection.Inject(method = "addAdditionalSaveData", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
    private void meldrite$writeSession(net.minecraft.nbt.CompoundTag nbt, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var bukkit = nbt.getCompound("bukkit"); var paper = nbt.getCompound("Paper");
        bukkit.putLong("firstPlayed", meldrite$playerState.firstPlayed);
        bukkit.putLong("lastPlayed", System.currentTimeMillis());
        bukkit.putString("lastKnownName", ((ServerPlayer) (Object) this).getGameProfile().getName());
        paper.putLong("LastLogin", meldrite$playerState.lastLogin); paper.putLong("LastSeen", System.currentTimeMillis());
        nbt.put("bukkit", bukkit); nbt.put("Paper", paper);
    }
    public CraftPlayer getBukkitEntity() {
        return (CraftPlayer) NativeEntityExtensions.bukkit((ServerPlayer) (Object) this);
    }
}
