package dev.meldrite.v1201.hook;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ResultContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ItemCombinerMenu.class)
public interface ForgingScreenHandlerPaperAccessMixin {
    @Accessor("access") ContainerLevelAccess meldrite$getContext();
    @Accessor("player") Player meldrite$getPlayer();
    @Mutable @Accessor("inputSlots") void meldrite$setInput(Container inventory);
    @Mutable @Accessor("resultSlots") void meldrite$setOutput(ResultContainer inventory);
}
