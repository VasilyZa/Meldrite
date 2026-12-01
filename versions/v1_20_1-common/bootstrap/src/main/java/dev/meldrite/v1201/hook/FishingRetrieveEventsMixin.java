package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeFishingEvents;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Collection;
import net.minecraft.advancements.critereon.FishingRodHookedTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FishingHook.class)
public abstract class FishingRetrieveEventsMixin {
    @WrapMethod(method = "retrieve", require = 1)
    private int meldrite$retrieve(ItemStack rod, Operation<Integer> original) {
        return NativeFishingEvents.retrieve((FishingHook) (Object) this, rod, () -> original.call(rod));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"), require = 1)
    private ObjectArrayList<ItemStack> meldrite$loot(LootTable table, LootParams params,
            Operation<ObjectArrayList<ItemStack>> original) {
        var loot = original.call(table, params);
        NativeFishingEvents.validateLoot((FishingHook) (Object) this);
        return loot;
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;pullEntity(Lnet/minecraft/world/entity/Entity;)V"), require = 1)
    private void meldrite$pull(FishingHook hook, Entity entity, Operation<Void> original) {
        NativeFishingEvents.pullCaught(hook, entity, () -> original.call(hook, entity));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/advancements/critereon/FishingRodHookedTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/projectile/FishingHook;Ljava/util/Collection;)V"), require = 2)
    private void meldrite$advancement(FishingRodHookedTrigger trigger, ServerPlayer player, ItemStack rod,
            FishingHook hook, Collection<ItemStack> loot, Operation<Void> original) {
        NativeFishingEvents.defer(hook, () -> original.call(trigger, player, rod, hook, loot));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;broadcastEntityEvent(Lnet/minecraft/world/entity/Entity;B)V"), require = 1)
    private void meldrite$pullAnimation(Level world, Entity entity, byte status, Operation<Void> original) {
        NativeFishingEvents.defer((FishingHook) (Object) this, () -> original.call(world, entity, status));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 2)
    private boolean meldrite$add(Level world, Entity entity, Operation<Boolean> original) {
        return NativeFishingEvents.add((FishingHook) (Object) this, world, entity, () -> original.call(world, entity));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"), require = 1)
    private int meldrite$experience(RandomSource random, int bound, Operation<Integer> original) {
        return NativeFishingEvents.experience((FishingHook) (Object) this, () -> original.call(random, bound));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/resources/ResourceLocation;I)V"), require = 1)
    private void meldrite$stat(Player player, ResourceLocation stat, int amount, Operation<Void> original) {
        NativeFishingEvents.defer((FishingHook) (Object) this, () -> original.call(player, stat, amount));
    }

    @WrapOperation(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;discard()V"), require = 1)
    private void meldrite$finish(FishingHook hook, Operation<Void> original, @Local(ordinal = 0) int damage) {
        NativeFishingEvents.finish(hook, damage, () -> original.call(hook));
    }
}
