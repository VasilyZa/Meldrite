package dev.meldrite.v1201.compat;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;

public final class NativeCraftingInput extends SimpleContainer implements CraftingContainer {
    private final int width;
    private final int height;
    public NativeCraftingInput(int width, int height) {
        super(width * height);
        this.width = width;
        this.height = height;
    }
    @Override public int getWidth() { return width; }
    @Override public int getHeight() { return height; }
    @Override public List<ItemStack> getItems() { return IntStream.range(0, getContainerSize()).mapToObj(this::getItem).toList(); }
    @Override public void fillStackedContents(StackedContents matcher) { getItems().forEach(matcher::accountStack); }
}
