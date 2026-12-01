package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.ScreenHandlerQuickCraftAccess;
import java.util.Set;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerMenu.class)
public abstract class ScreenHandlerQuickCraftStateMixin implements ScreenHandlerQuickCraftAccess {
    @Override @Accessor("quickcraftType") public abstract int meldrite$getQuickCraftButton();
    @Override @Accessor("quickcraftType") public abstract void meldrite$setQuickCraftButton(int value);
    @Override @Accessor("quickcraftStatus") public abstract int meldrite$getQuickCraftStage();
    @Override @Accessor("quickcraftStatus") public abstract void meldrite$setQuickCraftStage(int value);
    @Override @Accessor("quickcraftSlots") public abstract Set<Slot> meldrite$getQuickCraftSlots();
    @Override @Invoker("resetQuickCraft") public abstract void meldrite$endQuickCraft();
}
