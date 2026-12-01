package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(AbstractPiglin.class)
public interface AbstractPiglinEntityPaperAccessMixin {
    @Accessor("timeInOverworld") int meldrite$timeInOverworld();
    @Accessor("timeInOverworld") void meldrite$timeInOverworld(int ticks);
    @Invoker("isImmuneToZombification") boolean meldrite$isImmune();
}
