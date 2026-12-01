package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeBrewing;
import dev.meldrite.v1201.compat.NativeBrewingEvents;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.block.BrewingStartEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandEventsMixin {
    @Unique private static final ThreadLocal<NativeBrewing.Results> MELDRITE_RESULTS = new ThreadLocal<>();
    @Unique private static boolean meldrite$available(Level world) {
        return world instanceof ServerLevel && NativeEntityExtensions.eventsAvailable();
    }
    @Unique private static org.bukkit.block.Block meldrite$block(Level world, BlockPos pos) {
        return NativeEntityExtensions.world((ServerLevel) world).getBlockAt(pos.getX(), pos.getY(), pos.getZ());
    }
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void meldrite$input(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        var stand = (BrewingStandBlockEntity) (Object) this;
        if (slot >= 0 && slot < 3 && stand.getItem(slot).isEmpty() && NativeBrewing.input(stack)) cir.setReturnValue(true);
    }
    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void meldrite$fuel(Level world, BlockPos pos, BlockState state, BrewingStandBlockEntity stand, CallbackInfo ci) {
        var stack = stand.getItem(4);
        if (!meldrite$available(world) || stand.fuel > 0 || !stack.is(Items.BLAZE_POWDER)) return;
        var event = new BrewingStandFuelEvent(meldrite$block(world, pos), CraftItemStack.asCraftMirror(stack), 20);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) { ci.cancel(); return; }
        stand.fuel = event.getFuelPower();
        if (stand.fuel > 0 && event.isConsuming()) stack.shrink(1);
        stand.setChanged();
    }
    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z", ordinal = 0))
    private static boolean meldrite$nativeFuel(ItemStack stack, Item item, Operation<Boolean> original,
            Level world, BlockPos pos, BlockState state, BrewingStandBlockEntity stand) {
        return !meldrite$available(world) && original.call(stack, item);
    }
    @ModifyConstant(method = "serverTick", constant = @Constant(intValue = 400))
    private static int meldrite$start(int time, Level world, BlockPos pos, BlockState state, BrewingStandBlockEntity stand) {
        if (!meldrite$available(world)) return time;
        var event = new BrewingStartEvent(meldrite$block(world, pos), CraftItemStack.asCraftMirror(stand.getItem(3)), time);
        Bukkit.getPluginManager().callEvent(event);
        return event.getTotalBrewTime();
    }
    @WrapMethod(method = "doBrew")
    private static void meldrite$brew(Level world, BlockPos pos, NonNullList<ItemStack> inventory, Operation<Void> original) {
        if (NativeBrewing.usesLoaderRegistry() || !NativeBrewingEvents.available(world, pos)) {
            original.call(world, pos, inventory);
            return;
        }
        var outputs = new java.util.ArrayList<ItemStack>(3);
        for (int slot = 0; slot < 3; slot++) {
            outputs.add(PotionBrewing.mix(inventory.get(3), inventory.get(slot)).copy());
        }
        var event = NativeBrewingEvents.call(world, pos, outputs);
        if (event == null) {
            original.call(world, pos, inventory);
            return;
        }
        if (event.isCancelled()) return;
        var previous = MELDRITE_RESULTS.get();
        MELDRITE_RESULTS.set(new NativeBrewing.Results(event.getResults()));
        try {
            original.call(world, pos, inventory);
        } finally {
            if (previous == null) MELDRITE_RESULTS.remove();
            else MELDRITE_RESULTS.set(previous);
        }
    }
    // Forge replaces this operation with its registry and its dedicated event hook.
    @WrapOperation(method = "doBrew", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/alchemy/PotionBrewing;mix(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"), require = 0)
    private static ItemStack meldrite$result(ItemStack ingredient, ItemStack input, Operation<ItemStack> original) {
        var results = MELDRITE_RESULTS.get(); if (results == null) return original.call(ingredient, input);
        int index = results.index++;
        return index < results.items.size() ? CraftItemStack.asNMSCopy(results.items.get(index)) : ItemStack.EMPTY;
    }
}
