package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeCommandBlockOutput;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.world.level.block.entity.CommandBlockEntity$1")
public abstract class CommandBlockOutputMixin implements NativeCommandBlockOutput {
    @Shadow(aliases = {"field_11921", "f_59153_"}, remap = false) @Final private CommandBlockEntity this$0;

    @Override public CommandBlockEntity meldrite$commandBlock() { return this$0; }
}
