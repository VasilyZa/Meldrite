package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.animal.frog.Tadpole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(Tadpole.class)
public interface TadpoleEntityPaperAccessMixin { @Accessor("age") int meldrite$age(); @Accessor("age") void meldrite$age(int ticks); }
