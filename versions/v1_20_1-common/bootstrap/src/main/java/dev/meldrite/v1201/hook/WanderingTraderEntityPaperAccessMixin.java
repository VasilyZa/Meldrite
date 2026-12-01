package dev.meldrite.v1201.hook;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(WanderingTrader.class)
public interface WanderingTraderEntityPaperAccessMixin { @Accessor("wanderTarget") BlockPos meldrite$wanderTarget(); }
