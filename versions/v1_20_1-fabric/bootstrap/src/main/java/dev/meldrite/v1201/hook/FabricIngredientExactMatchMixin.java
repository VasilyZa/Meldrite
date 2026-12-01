package dev.meldrite.v1201.hook;

import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Makes Fabric's shapeless matcher evaluate exact choices through their predicate. */
@Mixin(Ingredient.class)
public abstract class FabricIngredientExactMatchMixin {
    @Shadow public boolean exact;

    public boolean requiresTesting() {
        return exact;
    }
}
