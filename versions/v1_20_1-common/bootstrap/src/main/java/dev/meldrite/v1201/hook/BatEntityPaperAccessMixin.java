package dev.meldrite.v1201.hook;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ambient.Bat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(Bat.class)
public interface BatEntityPaperAccessMixin { @Accessor("targetPosition") BlockPos meldrite$target(); @Accessor("targetPosition") void meldrite$target(BlockPos pos); }
