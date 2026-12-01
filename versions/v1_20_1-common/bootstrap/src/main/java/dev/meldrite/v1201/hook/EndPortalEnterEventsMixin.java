package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativePortalEnterEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EndPortalBlock.class)
public abstract class EndPortalEnterEventsMixin {
    @Inject(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;changeDimension(Lnet/minecraft/server/level/ServerLevel;)Lnet/minecraft/world/entity/Entity;"),
            cancellable = true, require = 1)
    private void meldrite$enter(BlockState state, Level world, BlockPos pos, Entity entity, CallbackInfo callback,
            @Local ServerLevel destination) {
        if (!NativePortalEnterEvents.enter(entity, world, pos, state)
                || destination.getServer().getLevel(destination.dimension()) != destination) callback.cancel();
    }
}
