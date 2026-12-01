package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerRecipeBook;
import net.minecraft.world.item.crafting.Recipe;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.event.player.PlayerRecipeDiscoverEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerRecipeBook.class)
public abstract class PlayerRecipeDiscoverEventsMixin {
    @Unique private final Set<ResourceLocation> meldrite$discovering = new HashSet<>();

    @WrapOperation(method = "addRecipes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/Recipe;isSpecial()Z"), require = 1)
    private boolean meldrite$discover(Recipe<?> recipe, Operation<Boolean> original,
            @Local(argsOnly = true) ServerPlayer player) {
        if (original.call(recipe)) return true;
        if (!NativeEntityExtensions.eventsAvailable()
                || PlayerRecipeDiscoverEvent.getHandlerList().getRegisteredListeners().length == 0) return false;
        NativeEntityExtensions.requireThread(player);
        if (!meldrite$discovering.add(recipe.getId())) return true;
        try {
            var event = new PlayerRecipeDiscoverEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                    CraftNamespacedKey.fromMinecraft(recipe.getId()));
            Bukkit.getPluginManager().callEvent(event);
            return event.isCancelled() || player.isRemoved();
        } finally {
            meldrite$discovering.remove(recipe.getId());
        }
    }
}
