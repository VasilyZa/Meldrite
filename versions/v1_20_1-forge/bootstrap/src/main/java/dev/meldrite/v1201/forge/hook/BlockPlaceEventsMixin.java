package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ForgeBlockPlaceEvents;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.BlockSnapshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Merges the two event decisions into Forge's existing snapshot commit and restoration. */
@Mixin(value = ForgeHooks.class, remap = false)
public abstract class BlockPlaceEventsMixin {
    @WrapOperation(method = "onPlaceItemIntoWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onBlockPlace(Lnet/minecraft/world/entity/Entity;Lnet/minecraftforge/common/util/BlockSnapshot;Lnet/minecraft/core/Direction;)Z"), require = 1)
    private static boolean meldrite$singlePlace(Entity entity, BlockSnapshot snapshot, Direction face,
            Operation<Boolean> original, UseOnContext context) {
        boolean cancelled = original.call(entity, snapshot, face);
        return ForgeBlockPlaceEvents.cancelled(context, List.of(snapshot), cancelled);
    }

    @WrapOperation(method = "onPlaceItemIntoWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onMultiBlockPlace(Lnet/minecraft/world/entity/Entity;Ljava/util/List;Lnet/minecraft/core/Direction;)Z"), require = 1)
    private static boolean meldrite$multiPlace(Entity entity, List<BlockSnapshot> snapshots, Direction face,
            Operation<Boolean> original, UseOnContext context) {
        boolean cancelled = original.call(entity, snapshots, face);
        return ForgeBlockPlaceEvents.cancelled(context, snapshots, cancelled);
    }
}
