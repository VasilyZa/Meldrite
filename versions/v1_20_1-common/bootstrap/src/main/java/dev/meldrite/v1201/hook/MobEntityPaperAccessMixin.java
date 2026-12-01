package dev.meldrite.v1201.hook;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Mob.class)
public interface MobEntityPaperAccessMixin {
 @Accessor("persistenceRequired") void meldrite$setPersistenceRequired(boolean value);
 @Accessor("handDropChances") float[] meldrite$getHandDropChances();
 @Accessor("armorDropChances") float[] meldrite$getArmorDropChances();
 @Accessor("lootTable") void meldrite$setLootTable(ResourceLocation value);
 @Accessor("lootTableSeed") void meldrite$setLootTableSeed(long value);
 @Accessor("goalSelector") GoalSelector meldrite$goalSelector();
 @Invoker("getAmbientSound") SoundEvent meldrite$ambientSound();
 @Invoker("isSunBurnTick") boolean meldrite$isInDaylight();
 @Invoker("serverAiStep") void meldrite$tickNewAi();
}
