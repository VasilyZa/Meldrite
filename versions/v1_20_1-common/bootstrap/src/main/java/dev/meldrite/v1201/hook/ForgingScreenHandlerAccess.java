package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemCombinerMenu.class)
public interface ForgingScreenHandlerAccess {
    @Accessor("access") ContainerLevelAccess meldrite$getContext();
    @Accessor("player") Player meldrite$getPlayer();
}
