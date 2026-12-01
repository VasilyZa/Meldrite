package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.monster.Endermite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(Endermite.class)
public interface EndermiteEntityPaperAccessMixin { @Accessor("life") int meldrite$lifetime(); @Accessor("life") void meldrite$lifetime(int ticks); }
