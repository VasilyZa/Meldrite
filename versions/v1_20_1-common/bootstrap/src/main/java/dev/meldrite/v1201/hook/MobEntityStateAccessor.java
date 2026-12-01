package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Mob.class)
public interface MobEntityStateAccessor {
    @Accessor("persistenceRequired") void meldrite$setPersistenceRequired(boolean persistent);
    @Accessor("handDropChances") float[] meldrite$getHandDropChances();
    @Accessor("armorDropChances") float[] meldrite$getArmorDropChances();
    @Accessor("lootTable") void meldrite$setLootTable(net.minecraft.resources.ResourceLocation table);
    @Accessor("lootTableSeed") void meldrite$setLootTableSeed(long seed);
    @Accessor("goalSelector") net.minecraft.world.entity.ai.goal.GoalSelector meldrite$goalSelector();
    @Invoker("getAmbientSound") net.minecraft.sounds.SoundEvent meldrite$ambientSound();
    @Invoker("isSunBurnTick") boolean meldrite$isInDaylight();
    @Invoker("serverAiStep") void meldrite$tickNewAi();
}
