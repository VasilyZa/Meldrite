package dev.meldrite.v1201.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;

/** Explicit Bukkit loot modifiers travel with the native context, including nested tables. */
public final class NativeLooting {
    public static final LootContextParam<Integer> MODIFIER = new LootContextParam<>(new ResourceLocation("bukkit", "looting_mod"));

    private NativeLooting() { }

    public static LootContextParamSet parameters(LootContextParamSet original) {
        var builder = LootContextParamSet.builder();
        for (var parameter : original.getAllowed()) {
            if (original.getRequired().contains(parameter)) builder.required(parameter);
            else builder.optional(parameter);
        }
        if (!original.isAllowed(MODIFIER)) builder.optional(MODIFIER);
        return builder.build();
    }

    public static int modifier(LootContext context, int nativeModifier) {
        Integer explicit = context.getParamOrNull(MODIFIER);
        return explicit == null ? nativeModifier : explicit;
    }

    public static int bonusModifier(LootContext context, int nativeModifier) {
        Integer explicit = context.getParamOrNull(MODIFIER);
        return explicit == null ? nativeModifier : Math.max(0, explicit);
    }
}
