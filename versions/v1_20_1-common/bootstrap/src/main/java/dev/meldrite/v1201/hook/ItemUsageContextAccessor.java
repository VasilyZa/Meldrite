package dev.meldrite.v1201.hook;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(UseOnContext.class)
public interface ItemUsageContextAccessor {
    @Invoker("<init>")
    static UseOnContext meldrite$create(Level world, Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        throw new AssertionError("Mixin invoker stub");
    }
}
