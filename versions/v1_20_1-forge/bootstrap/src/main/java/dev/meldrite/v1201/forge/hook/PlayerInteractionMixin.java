package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ForgePlayerInteractionEvents;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativePlayerMiningState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Forge's item-first, sneak-bypass and native result handling in the original method. */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerInteractionMixin {
    @Shadow @Final protected ServerPlayer player;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), require = 1)
    private void meldrite$requireMiningThread(BlockPos position, ServerboundPlayerActionPacket.Action action,
            Direction face, int worldHeight, int sequence, CallbackInfo callback) {
        NativeEntityExtensions.requireThread(player);
    }

    @WrapOperation(method = "handleBlockBreakAction", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/common/ForgeHooks;onLeftClickBlock(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickBlock;"), require = 1)
    private LeftClickBlock meldrite$coordinateLeftClick(net.minecraft.world.entity.player.Player actor,
            BlockPos position, Direction face, ServerboundPlayerActionPacket.Action action,
            Operation<LeftClickBlock> original) {
        return ForgePlayerInteractionEvents.leftClick((ServerPlayer) actor, (NativePlayerMiningState) this,
                action, original.call(actor, position, face, action));
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), require = 1)
    private void meldrite$requireInteractionThread(ServerPlayer player, Level world, ItemStack stack,
            InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> callback) {
        NativeEntityExtensions.requireThread(player);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/common/ForgeHooks;onRightClickBlock(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickBlock;"), require = 1)
    private RightClickBlock meldrite$coordinateRightClick(net.minecraft.world.entity.player.Player player,
            InteractionHand hand, BlockPos position, BlockHitResult hit, Operation<RightClickBlock> original) {
        return ForgePlayerInteractionEvents.rightClick((ServerPlayer) player, original.call(player, hand, position, hit));
    }
}
