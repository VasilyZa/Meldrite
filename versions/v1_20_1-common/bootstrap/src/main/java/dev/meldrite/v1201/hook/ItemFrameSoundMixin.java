package dev.meldrite.v1201.hook;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ItemFrame.class)
public abstract class ItemFrameSoundMixin {
    @WrapWithCondition(method = "setItem(Lnet/minecraft/world/item/ItemStack;Z)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"))
    private boolean meldrite$itemSound(ItemFrame frame, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) { return dev.meldrite.v1201.compat.NativeItemFrameItems.playSound(); }
}
