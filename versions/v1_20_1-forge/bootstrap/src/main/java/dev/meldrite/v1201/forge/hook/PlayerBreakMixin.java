package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeBlockBreakContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Preserves Forge's complete destruction pipeline inside an exception-safe drop scope. */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerBreakMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean meldrite$breakScope(BlockPos position, Operation<Boolean> original) {
        try (var context = NativeBlockBreakContext.open(player, position)) {
            return context.complete(original.call(position));
        }
    }
}
