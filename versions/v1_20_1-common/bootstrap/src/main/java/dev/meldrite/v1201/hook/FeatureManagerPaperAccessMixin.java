package dev.meldrite.v1201.hook;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlag;
import net.minecraft.world.flag.FeatureFlagRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(FeatureFlagRegistry.class)
public interface FeatureManagerPaperAccessMixin { @Accessor("names") Map<ResourceLocation, FeatureFlag> meldrite$getFeatureFlags(); }
