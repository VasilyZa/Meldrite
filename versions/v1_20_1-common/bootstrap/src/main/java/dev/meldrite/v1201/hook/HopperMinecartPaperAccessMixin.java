package dev.meldrite.v1201.hook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(targets = "net.minecraft.world.level.block.entity.HopperBlockEntity")
public interface HopperMinecartPaperAccessMixin {
    @Accessor("cooldownTime") int meldrite$getCooldown();
    @Accessor("cooldownTime") void meldrite$setCooldown(int value);
}
