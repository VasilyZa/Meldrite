package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.meldrite.v1201.compat.NativeLooting;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve Forge's looting event before applying an explicit Bukkit context value. */
@Mixin(LootContext.class)
public abstract class LootContextModifierMixin {
    @ModifyReturnValue(method = "getLootingModifier", at = @At("RETURN"), remap = false, require = 1)
    private int meldrite$explicitLooting(int nativeModifier) {
        return NativeLooting.modifier((LootContext) (Object) this, nativeModifier);
    }
}
