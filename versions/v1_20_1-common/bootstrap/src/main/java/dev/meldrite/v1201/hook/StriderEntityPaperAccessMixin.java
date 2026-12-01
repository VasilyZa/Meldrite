package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.ItemBasedSteering;
import net.minecraft.world.entity.monster.Strider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(Strider.class)
public interface StriderEntityPaperAccessMixin { @Accessor("steering") ItemBasedSteering meldrite$steering(); }
