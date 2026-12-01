package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import dev.meldrite.v1201.compat.NativeTntEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.TntBlock;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.core.dispenser.DispenseItemBehavior$18")
public abstract class DispenserIgnitionEventsMixin {
    @Inject(method = "execute", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            cancellable = true, require = 1)
    private void meldrite$ignite(BlockSource source, ItemStack item, CallbackInfoReturnable<ItemStack> callback,
            @Local(index = 5) BlockPos target) {
        ItemStack before = item.copy();
        if (!NativeIgnitionEvents.allow(source.getLevel(), target, BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL,
                null, source.getPos()) || !ItemStack.matches(item, before)) {
            ((OptionalDispenseItemBehavior) (Object) this).setSuccess(false);
            callback.setReturnValue(item);
        }
    }

    // Forge routes this native branch through IForgeBlock, retaining the same priming decision.
    @Inject(method = "execute", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/TntBlock;explode(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;onCaughtFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V", remap = false)
    }, cancellable = true, require = 1, allow = 1)
    private void meldrite$tnt(BlockSource source, ItemStack item, CallbackInfoReturnable<ItemStack> callback,
            @Local(index = 5) BlockPos target) {
        if (!(source.getLevel().getBlockState(target).getBlock() instanceof TntBlock)) return;
        ItemStack before = item.copy();
        if (!NativeTntEvents.allow(source.getLevel(), target, TNTPrimeEvent.PrimeCause.DISPENSER,
                null, source.getPos()) || !ItemStack.matches(item, before)) {
            ((OptionalDispenseItemBehavior) (Object) this).setSuccess(false);
            callback.setReturnValue(item);
        }
    }
}
