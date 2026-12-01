package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeViewerState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ContainerOpenersCounter.class)
public abstract class ViewerCountPaperMixin implements NativeViewerState {
    @Unique private boolean meldrite$opened;
    @Override public boolean meldrite$isOpen() { return meldrite$opened; }
    @Override public void meldrite$setOpen(Level world, BlockPos position, BlockState state, boolean value) {
        if (meldrite$opened == value) return;
        meldrite$opened = value;
        ((ContainerOpenersCounter) (Object) this).recheckOpeners(world, position, state);
    }
    @Inject(method = "getOpenCount", at = @At("RETURN"), cancellable = true)
    private void meldrite$includeApiViewer(Level world, BlockPos position, CallbackInfoReturnable<Integer> callback) {
        if (meldrite$opened) callback.setReturnValue(callback.getReturnValue() + 1);
    }
}
