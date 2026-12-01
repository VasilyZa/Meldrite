package dev.meldrite.v1201.hook;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(SmithingTransformRecipe.class)
public interface SmithingTransformPaperAccessMixin extends dev.meldrite.v1201.compat.SmithingRecipeAccess {
    @Override @Accessor("template") Ingredient meldrite$getTemplate();
    @Override @Accessor("base") Ingredient meldrite$getBase();
    @Override @Accessor("addition") Ingredient meldrite$getAddition();
}
