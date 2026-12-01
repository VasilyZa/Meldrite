package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.Interaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Interaction.class)
public interface InteractionEntityPaperAccessMixin {
    @Invoker("setWidth") void meldrite$setWidth(float value);
    @Invoker("getWidth") float meldrite$getWidth();
    @Invoker("setHeight") void meldrite$setHeight(float value);
    @Invoker("getHeight") float meldrite$getHeight();
    @Invoker("setResponse") void meldrite$setResponse(boolean value);
    @Invoker("getResponse") boolean meldrite$getResponse();
    @Accessor("attack") Interaction.PlayerAction meldrite$attack();
    @Accessor("interaction") Interaction.PlayerAction meldrite$interaction();
}
