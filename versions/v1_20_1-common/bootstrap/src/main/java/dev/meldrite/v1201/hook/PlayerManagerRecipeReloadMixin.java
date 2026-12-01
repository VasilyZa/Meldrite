package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeRecipes;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;

/** Paper's recipe-only reload sends native recipes and each player's initial recipe book. */
@Mixin(PlayerList.class)
public abstract class PlayerManagerRecipeReloadMixin {
    public void reloadRecipeData() {
        NativeRecipes.synchronize((PlayerList) (Object) this);
    }
}
