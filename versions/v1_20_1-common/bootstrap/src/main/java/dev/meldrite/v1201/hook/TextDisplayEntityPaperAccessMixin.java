package dev.meldrite.v1201.hook;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Display.TextDisplay.class)
public interface TextDisplayEntityPaperAccessMixin {
    @Invoker("getText") Component meldrite$text();
    @Invoker("setText") void meldrite$text(Component value);
    @Invoker("getLineWidth") int meldrite$lineWidth();
    @Invoker("setLineWidth") void meldrite$lineWidth(int value);
    @Invoker("getTextOpacity") byte meldrite$opacity();
    @Invoker("setTextOpacity") void meldrite$opacity(byte value);
    @Invoker("getBackgroundColor") int meldrite$background();
    @Invoker("setBackgroundColor") void meldrite$background(int value);
    @Invoker("getFlags") byte meldrite$flags();
    @Invoker("setFlags") void meldrite$flags(byte value);
}
