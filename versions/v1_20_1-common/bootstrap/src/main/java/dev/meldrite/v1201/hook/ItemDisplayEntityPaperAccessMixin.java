package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Display.ItemDisplay.class)
public interface ItemDisplayEntityPaperAccessMixin {
    @Invoker("getItemStack") ItemStack meldrite$item();
    @Invoker("setItemStack") void meldrite$item(ItemStack value);
    @Invoker("getItemTransform") ItemDisplayContext meldrite$mode();
    @Invoker("setItemTransform") void meldrite$mode(ItemDisplayContext value);
}
