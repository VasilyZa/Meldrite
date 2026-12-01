package dev.meldrite.v1201.hook;
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Cancellable;
@Mixin(ItemFrame.class)
public abstract class ItemFrameChangeEventsMixin {
    @WrapOperation(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;setItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void meldrite$place(ItemFrame frame, ItemStack item, Operation<Void> original, @Local(argsOnly = true) Player player, @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        var event = dev.meldrite.v1201.compat.NativeDecorationEvents.itemChange(frame, player, item, ItemFrameChangeAction.PLACE);
        if (event != null && event.isCancelled()) { callback.setReturnValue(InteractionResult.FAIL); return; }
        original.call(frame, event == null ? item : org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(event.getItemStack()));
    }
    @Inject(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;getRotateItemSound()Lnet/minecraft/sounds/SoundEvent;"), cancellable = true)
    private void meldrite$rotate(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        var frame = (ItemFrame) (Object) this; var event = dev.meldrite.v1201.compat.NativeDecorationEvents.itemChange(frame, player, frame.getItem(), ItemFrameChangeAction.ROTATE);
        if (event == null) return; if (event.isCancelled()) { callback.setReturnValue(InteractionResult.FAIL); return; }
        dev.meldrite.v1201.compat.NativeItemFrameItems.set(frame, org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(event.getItemStack()), false);
    }
    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;dropItem(Lnet/minecraft/world/entity/Entity;Z)V"), cancellable = true)
    private void meldrite$remove(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        var frame = (ItemFrame) (Object) this; if (!(source.getEntity() instanceof Player player)) return;
        var event = dev.meldrite.v1201.compat.NativeDecorationEvents.itemChange(frame, player, frame.getItem(), ItemFrameChangeAction.REMOVE);
        if (event == null) return; if (event.isCancelled()) { callback.setReturnValue(true); return; }
        dev.meldrite.v1201.compat.NativeItemFrameItems.set(frame, org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(event.getItemStack()), false);
    }
}
