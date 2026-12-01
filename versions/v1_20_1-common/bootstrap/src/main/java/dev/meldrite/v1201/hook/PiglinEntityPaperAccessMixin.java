package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.monster.piglin.Piglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Piglin.class)
public interface PiglinEntityPaperAccessMixin {
    @Accessor("cannotHunt") boolean meldrite$cannotHunt();
    @Accessor("cannotHunt") void meldrite$cannotHunt(boolean value);
    @Invoker("isChargingCrossbow") boolean meldrite$isCharging();
}
