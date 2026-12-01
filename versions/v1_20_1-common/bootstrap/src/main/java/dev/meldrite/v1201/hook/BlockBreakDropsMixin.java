package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeBlockBreakContext;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the active break's drop decision to drops originating at its block position. */
@Mixin(Block.class)
public abstract class BlockBreakDropsMixin {
    @Inject(method = "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$filterBlockDrops(Level level, BlockPos position, ItemStack stack, CallbackInfo callback) {
        if (NativeBlockBreakContext.suppresses(level, position)) callback.cancel();
    }

    @Inject(method = "popResourceFromFace", at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$filterFaceDrops(Level level, BlockPos position, Direction face,
            ItemStack stack, CallbackInfo callback) {
        if (NativeBlockBreakContext.suppresses(level, position)) callback.cancel();
    }

    @WrapOperation(method = {
            "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V",
            "popResourceFromFace"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 2, allow = 2)
    private static void meldrite$dropOrigin(Level world, Supplier<ItemEntity> supplier, ItemStack stack,
            Operation<Void> original, @Local(argsOnly = true) BlockPos position) {
        NativeBlockBreakContext.drops(world, position, () -> original.call(world, supplier, stack));
    }

    @WrapOperation(method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1, allow = 1)
    private static boolean meldrite$deferDrop(Level world, Entity entity, Operation<Boolean> original) {
        if (NativeBlockBreakContext.defer(world, entity, item -> original.call(world, item))) return false;
        return original.call(world, entity);
    }
}
