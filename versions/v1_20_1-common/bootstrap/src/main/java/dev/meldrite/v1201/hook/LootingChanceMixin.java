package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeLooting;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithLootingCondition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LootItemRandomChanceWithLootingCondition.class)
public abstract class LootingChanceMixin {
    @ModifyVariable(method = "test(Lnet/minecraft/world/level/storage/loot/LootContext;)Z",
            at = @At("LOAD"), ordinal = 0, require = 1)
    private int meldrite$explicitLooting(int nativeModifier, LootContext context) {
        return NativeLooting.modifier(context, nativeModifier);
    }
}
