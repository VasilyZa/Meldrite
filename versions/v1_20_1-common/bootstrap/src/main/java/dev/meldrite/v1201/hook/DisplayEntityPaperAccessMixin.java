package dev.meldrite.v1201.hook;
import com.mojang.math.Transformation;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Display.class)
public interface DisplayEntityPaperAccessMixin {
    @Invoker("createTransformation") static Transformation meldrite$transformation(SynchedEntityData tracker) { throw new AssertionError(); }
    @Invoker("setTransformation") void meldrite$transformation(Transformation value);
    @Invoker("getInterpolationDuration") int meldrite$duration();
    @Invoker("setInterpolationDuration") void meldrite$duration(int value);
    @Invoker("getInterpolationDelay") int meldrite$delay();
    @Invoker("setInterpolationDelay") void meldrite$delay(int value);
    @Invoker("getBillboardConstraints") Display.BillboardConstraints meldrite$billboard();
    @Invoker("setBillboardConstraints") void meldrite$billboard(Display.BillboardConstraints value);
    @Invoker("getBrightnessOverride") Brightness meldrite$brightness();
    @Invoker("setBrightnessOverride") void meldrite$brightness(Brightness value);
    @Invoker("getViewRange") float meldrite$viewRange();
    @Invoker("setViewRange") void meldrite$viewRange(float value);
    @Invoker("getShadowRadius") float meldrite$shadowRadius();
    @Invoker("setShadowRadius") void meldrite$shadowRadius(float value);
    @Invoker("getShadowStrength") float meldrite$shadowStrength();
    @Invoker("setShadowStrength") void meldrite$shadowStrength(float value);
    @Invoker("getWidth") float meldrite$width();
    @Invoker("setWidth") void meldrite$width(float value);
    @Invoker("getHeight") float meldrite$height();
    @Invoker("setHeight") void meldrite$height(float value);
    @Invoker("getGlowColorOverride") int meldrite$glow();
    @Invoker("setGlowColorOverride") void meldrite$glow(int value);
}
