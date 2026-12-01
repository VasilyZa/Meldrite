package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeFishingEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FishingRodItem.class)
public abstract class FishingRodEventsMixin {
    @WrapMethod(method = "use", require = 1)
    private InteractionResultHolder<ItemStack> meldrite$use(Level world, Player player, InteractionHand hand,
            Operation<InteractionResultHolder<ItemStack>> original) {
        return NativeFishingEvents.use(world, player, hand, () -> original.call(world, player, hand));
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;retrieve(Lnet/minecraft/world/item/ItemStack;)I"), require = 1)
    private int meldrite$retrieve(FishingHook hook, ItemStack rod, Operation<Integer> original,
            @Local(argsOnly = true) Player player) {
        return NativeFishingEvents.retrieveFromRod(player, hook, rod, () -> original.call(hook, rod));
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean meldrite$cast(Level world, Entity entity, Operation<Boolean> original,
            @Local(argsOnly = true) Player player) {
        return NativeFishingEvents.cast(player, world, entity, () -> original.call(world, entity));
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"), require = 2)
    private void meldrite$sound(Level world, Player excluded, double x, double y, double z, SoundEvent sound,
            SoundSource category, float volume, float pitch, Operation<Void> original,
            @Local(argsOnly = true) Player player) {
        NativeFishingEvents.rodSound(player, () -> original.call(world, excluded, x, y, z, sound, category, volume, pitch));
    }
}
