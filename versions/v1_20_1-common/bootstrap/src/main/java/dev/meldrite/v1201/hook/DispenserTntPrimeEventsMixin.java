package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeTntEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import org.bukkit.event.block.TNTPrimeEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.core.dispenser.DispenseItemBehavior$20")
public abstract class DispenserTntPrimeEventsMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$prime(BlockSource source, ItemStack item, CallbackInfoReturnable<ItemStack> callback) {
        BlockPos target = source.getPos().relative(source.getBlockState().getValue(DispenserBlock.FACING));
        ItemStack before = item.copy();
        if (!NativeTntEvents.allow(source.getLevel(), target, TNTPrimeEvent.PrimeCause.DISPENSER,
                null, source.getPos()) || !ItemStack.matches(item, before)) callback.setReturnValue(item);
    }
}
