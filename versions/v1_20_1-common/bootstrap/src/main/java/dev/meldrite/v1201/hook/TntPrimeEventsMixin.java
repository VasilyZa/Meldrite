package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeTntEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.bukkit.event.block.TNTPrimeEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TntBlock.class)
public abstract class TntPrimeEventsMixin {
    @WrapOperation(method = "onPlace", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$placedSignal(Level world, BlockPos pos, Operation<Boolean> original) {
        return original.call(world, pos)
                && NativeTntEvents.allow(world, pos, TNTPrimeEvent.PrimeCause.REDSTONE, null, null);
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$changedSignal(Level world, BlockPos pos, Operation<Boolean> original,
            BlockState state, Level owner, BlockPos target, Block source, BlockPos sourcePos, boolean moving) {
        return original.call(world, pos)
                && NativeTntEvents.allow(world, pos, TNTPrimeEvent.PrimeCause.REDSTONE, null, sourcePos);
    }

    @ModifyExpressionValue(method = "playerWillDestroy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"),
            require = 1)
    private Comparable<?> meldrite$breakPrime(Comparable<?> unstable, Level world, BlockPos pos,
            BlockState state, Player player) {
        return Boolean.TRUE.equals(unstable)
                && NativeTntEvents.allow(world, pos, TNTPrimeEvent.PrimeCause.BLOCK_BREAK, player, null);
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$playerPrime(BlockState state, Level world, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> callback) {
        ItemStack item = player.getItemInHand(hand);
        if (!item.is(Items.FLINT_AND_STEEL) && !item.is(Items.FIRE_CHARGE)
                || world.isClientSide || !NativeEntityExtensions.eventsAvailable()) return;
        ItemStack before = item.copy();
        var position = player.position();
        if (!NativeTntEvents.allow(world, pos, TNTPrimeEvent.PrimeCause.PLAYER, player, null)
                || player.getItemInHand(hand) != item || !ItemStack.matches(item, before)
                || !player.position().equals(position)) callback.setReturnValue(InteractionResult.CONSUME);
    }

    @ModifyExpressionValue(method = "onProjectileHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/Projectile;mayInteract(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"),
            require = 1)
    private boolean meldrite$projectilePrime(boolean permitted, Level world, BlockState state,
            BlockHitResult hit, Projectile projectile) {
        return permitted && NativeTntEvents.allow(world, hit.getBlockPos(), TNTPrimeEvent.PrimeCause.PROJECTILE,
                projectile, null);
    }
}
