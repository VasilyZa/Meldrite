package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDeathEvents;
import java.util.Collection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ForgeHooks.class, remap = false)
public abstract class ForgeHooksPlayerDeathTossMixin {
    @WrapMethod(method = "onPlayerTossEvent", require = 1)
    private static ItemEntity meldrite$preserveDeathCapture(Player player, ItemStack stack, boolean includeName,
                                                           Operation<ItemEntity> original) {
        if (!NativeDeathEvents.collecting(player)) return original.call(player, stack, includeName);
        Collection<ItemEntity> previous = player.captureDrops();
        try {
            return original.call(player, stack, includeName);
        } finally {
            player.captureDrops(previous);
        }
    }

    @WrapOperation(method = "onPlayerTossEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z",
            remap = true), require = 1)
    private static boolean meldrite$deferDeathMenuDrop(Level world, Entity entity, Operation<Boolean> original,
                                                      Player player, ItemStack stack, boolean includeName) {
        if (entity instanceof ItemEntity item && NativeDeathEvents.deferItem(player, item,
                drop -> original.call(world, drop))) return false;
        return original.call(world, entity);
    }
}
