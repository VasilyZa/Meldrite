package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativePlayerInteractionEvents;
import dev.meldrite.v1201.compat.NativePlayerMiningState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Carries Bukkit's separate block/item decisions back into the native interaction path. */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerInteractionMixin {
    @Shadow @Final protected ServerPlayer player;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$denyCancelledMiningFinish(BlockPos position, ServerboundPlayerActionPacket.Action action,
            Direction face, int worldHeight, int sequence, CallbackInfo callback) {
        if (((NativePlayerMiningState) this).meldrite$rejectCancelledMiningFinish(position, action, face)) {
            callback.cancel();
        }
    }

    @Inject(method = "handleBlockBreakAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;mayInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;)Z"),
            cancellable = true, require = 1)
    private void meldrite$leftClickBlock(BlockPos position, ServerboundPlayerActionPacket.Action action,
            Direction face, int worldHeight, int sequence, CallbackInfo callback) {
        // Only START_DESTROY_BLOCK reaches this call site, after reach/height checks.
        // Selecting a block must work in protected areas too; uncancelled clicks
        // still pass through the original modify gate before any native mutation.
        var event = NativePlayerInteractionEvents.block(player, InteractionHand.MAIN_HAND, position, face, null, false);
        if (event != null && (event.useInteractedBlock() == Event.Result.DENY
                || event.useItemInHand() == Event.Result.DENY)) {
            ((NativePlayerMiningState) this).meldrite$cancelMiningStart(position, face);
            callback.cancel();
        }
    }

    @Inject(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getBlock()Lnet/minecraft/world/level/block/Block;", ordinal = 0),
            cancellable = true, require = 1)
    private void meldrite$rightClickBlock(ServerPlayer actor, Level world, ItemStack stack,
            InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> callback,
            @Share("meldrite$interaction") LocalRef<PlayerInteractEvent> shared) {
        var event = NativePlayerInteractionEvents.block(actor, hand, hit.getBlockPos(), hit.getDirection(), hit.getLocation(), true);
        shared.set(event);
        if (event != null && event.useInteractedBlock() == Event.Result.DENY
                && event.useItemInHand() == Event.Result.DENY) {
            NativePlayerInteractionEvents.resync(actor, hit.getBlockPos(), hit.getDirection());
            callback.setReturnValue(InteractionResult.FAIL);
        }
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"), require = 1)
    private InteractionResult meldrite$useClickedBlock(BlockState state, Level world,
            net.minecraft.world.entity.player.Player actor, InteractionHand hand, BlockHitResult hit,
            Operation<InteractionResult> original,
            @Share("meldrite$interaction") LocalRef<PlayerInteractEvent> shared) {
        var event = shared.get();
        if (event != null && event.useInteractedBlock() == Event.Result.DENY) {
            NativePlayerInteractionEvents.resync((ServerPlayer) actor, hit.getBlockPos(), hit.getDirection());
            return InteractionResult.PASS;
        }
        return original.call(state, world, actor, hand, hit);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getMenuProvider(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/MenuProvider;"), require = 1)
    private MenuProvider meldrite$spectatorBlockUse(BlockState state, Level world,
            BlockPos position, Operation<MenuProvider> original,
            @Share("meldrite$interaction") LocalRef<PlayerInteractEvent> shared) {
        var event = shared.get();
        return event != null && event.useInteractedBlock() == Event.Result.DENY
                ? null : original.call(state, world, position);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"), require = 2)
    private InteractionResult meldrite$useHeldItem(ItemStack stack, UseOnContext context,
            Operation<InteractionResult> original,
            @Share("meldrite$interaction") LocalRef<PlayerInteractEvent> shared) {
        var event = shared.get();
        if (event != null && event.useItemInHand() == Event.Result.DENY) {
            NativePlayerInteractionEvents.resync((ServerPlayer) context.getPlayer(), context.getClickedPos(), context.getClickedFace());
            return InteractionResult.FAIL;
        }
        return original.call(stack, context);
    }
}
