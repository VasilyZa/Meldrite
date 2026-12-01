package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativePortalEnterEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalEnterEventsMixin {
    @Inject(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;handleInsidePortal(Lnet/minecraft/core/BlockPos;)V"),
            cancellable = true, require = 1)
    private void meldrite$enter(BlockState state, Level world, BlockPos pos, Entity entity, CallbackInfo callback) {
        if (!NativePortalEnterEvents.enter(entity, world, pos, state)) callback.cancel();
    }
}
