package dev.meldrite.v1201.hook;

import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Sniffer.class)
public interface SnifferEntityPaperAccessMixin {
    @Invoker("getState") Sniffer.State meldrite$state();
    @Invoker("getExploredPositions") Stream<GlobalPos> meldrite$explored();
    @Invoker("storeExploredPosition") Sniffer meldrite$explore(BlockPos pos);
    @Invoker("calculateDigPosition") Optional<BlockPos> meldrite$digLocation();
    @Invoker("canDig") boolean meldrite$canDig();
}
