package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Display.BlockDisplay.class)
public interface BlockDisplayEntityPaperAccessMixin {
    @Invoker("getBlockState") BlockState meldrite$block();
    @Invoker("setBlockState") void meldrite$block(BlockState value);
}
