package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDeathEvents;
import dev.meldrite.v1201.compat.NativePlayerDeathAccess;
import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathEventsMixin implements NativePlayerDeathAccess {
    @Unique private NativePlayerDeathEvents.Result meldrite$deathResult;
    @Unique private List<ItemStack> meldrite$deathRecovery = new ArrayList<>();

    @Override
    public NativePlayerDeathEvents.Result meldrite$playerDeathResult() {
        return meldrite$deathResult;
    }

    @Override
    public void meldrite$playerDeathResult(NativePlayerDeathEvents.Result result) {
        meldrite$deathResult = result;
    }

    @Override
    public List<ItemStack> meldrite$playerDeathRecovery() {
        return meldrite$deathRecovery;
    }

    @Override
    public void meldrite$playerDeathRecovery(List<ItemStack> items) {
        meldrite$deathRecovery = items;
    }

    @Inject(method = "doTick", at = @At("HEAD"), require = 1)
    private void meldrite$returnAbortedMenuItems(CallbackInfo callback) {
        NativePlayerDeathEvents.recoverMenuItems((ServerPlayer) (Object) this);
    }

    @WrapMethod(method = "die", require = 1)
    private void meldrite$playerDeath(DamageSource source, Operation<Void> original) {
        NativePlayerDeathEvents.die((ServerPlayer) (Object) this, source, original);
    }

    @Inject(method = "die", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/GameRules;RULE_SHOWDEATHMESSAGES:Lnet/minecraft/world/level/GameRules$Key;",
            opcode = Opcodes.GETSTATIC), cancellable = true, require = 1)
    private void meldrite$beforeDeathEffects(DamageSource source, CallbackInfo callback) {
        if (!NativePlayerDeathEvents.prepare((ServerPlayer) (Object) this, source)) callback.cancel();
    }

    @WrapOperation(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z", ordinal = 0),
            require = 1)
    private boolean meldrite$deathMessageVisibility(GameRules rules, GameRules.Key<GameRules.BooleanValue> key,
                                                   Operation<Boolean> original) {
        return NativePlayerDeathEvents.showMessage((ServerPlayer) (Object) this, original.call(rules, key));
    }

    @WrapOperation(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/CombatTracker;getDeathMessage()Lnet/minecraft/network/chat/Component;"),
            require = 1)
    private Component meldrite$editedDeathMessage(CombatTracker tracker, Operation<Component> original) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        return NativePlayerDeathEvents.prepared(player) ? NativePlayerDeathEvents.message(player) : original.call(tracker);
    }

    @WrapOperation(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;dropAllDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;)V"),
            require = 1)
    private void meldrite$avoidSecondLootGeneration(ServerPlayer player, DamageSource source, Operation<Void> original) {
        // The same native method already ran at the pre-packet anchor, including Forge hooks.
        if (!NativePlayerDeathEvents.prepared(player)) original.call(player, source);
    }

    @WrapOperation(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1)
    private boolean meldrite$deferInventoryDrop(Level world, Entity entity, Operation<Boolean> original) {
        if (entity instanceof ItemEntity item && NativeDeathEvents.deferItem((ServerPlayer) (Object) this,
                item, drop -> original.call(world, drop))) return false;
        return original.call(world, entity);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"), require = 1)
    private void meldrite$saveDeathDecision(CompoundTag tag, CallbackInfo callback) {
        NativePlayerDeathEvents.save((ServerPlayer) (Object) this, tag);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"), require = 1)
    private void meldrite$loadDeathDecision(CompoundTag tag, CallbackInfo callback) {
        NativePlayerDeathEvents.load((ServerPlayer) (Object) this, tag);
    }
}
