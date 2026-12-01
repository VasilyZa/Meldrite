package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeBlockBreakContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Includes a broken container's native inventory drops in its block drop event. */
@Mixin(Containers.class)
public abstract class ContainerBlockDropsMixin {
    @WrapMethod(method = "dropItemStack")
    private static void meldrite$dropOrigin(Level world, double x, double y, double z, ItemStack stack,
                                           Operation<Void> original) {
        NativeBlockBreakContext.drops(world, BlockPos.containing(x, y, z),
                () -> original.call(world, x, y, z, stack));
    }

    @WrapOperation(method = "dropItemStack", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1, allow = 1)
    private static boolean meldrite$deferDrop(Level world, Entity entity, Operation<Boolean> original) {
        if (NativeBlockBreakContext.defer(world, entity, item -> original.call(world, item))) return false;
        return original.call(world, entity);
    }
}
