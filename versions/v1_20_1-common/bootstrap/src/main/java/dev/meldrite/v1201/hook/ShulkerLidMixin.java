package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeShulkerLid;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShulkerBoxBlockEntity.class)
public abstract class ShulkerLidMixin implements NativeShulkerLid {
    @Shadow private int openCount;
    @Unique private boolean meldrite$opened;
    @Override public boolean meldrite$isOpen() { return meldrite$opened; }
    @Override public void meldrite$setOpen(boolean value) { meldrite$opened = value; }
    @ModifyArg(method = {"startOpen", "stopOpen"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;blockEvent(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;II)V"), index = 3)
    private int meldrite$includeApiViewer(int count) { return count + (meldrite$opened ? 1 : 0); }
    @Inject(method = "triggerEvent", at = @At("RETURN"))
    private void meldrite$restorePlayerCount(int type, int count, CallbackInfoReturnable<Boolean> callback) {
        var world = ((ShulkerBoxBlockEntity) (Object) this).getLevel();
        if (type == 1 && meldrite$opened && world != null && !world.isClientSide()) openCount = Math.max(0, count - 1);
    }
}
