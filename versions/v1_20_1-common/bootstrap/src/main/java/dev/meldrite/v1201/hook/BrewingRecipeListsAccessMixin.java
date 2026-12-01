package dev.meldrite.v1201.hook;

import java.util.List;
import net.minecraft.world.item.alchemy.PotionBrewing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PotionBrewing.class)
public interface BrewingRecipeListsAccessMixin {
    @Accessor("POTION_MIXES") static List<?> meldrite$potionRecipes() { throw new AssertionError("Mixin not applied"); }
    @Accessor("CONTAINER_MIXES") static List<?> meldrite$itemRecipes() { throw new AssertionError("Mixin not applied"); }
    @Accessor("ALLOWED_CONTAINERS") static List<?> meldrite$potionTypes() { throw new AssertionError("Mixin not applied"); }
}
