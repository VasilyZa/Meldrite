package dev.meldrite.v1201.hook;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(LightningBolt.class)
public interface LightningEntityPaperAccessMixin {
    @Accessor("visualOnly") boolean meldrite$isCosmetic();
    @Accessor("flashes") int meldrite$getRemainingActions();
    @Accessor("flashes") void meldrite$setRemainingActions(int value);
    @Accessor("life") int meldrite$getAmbientTick();
    @Accessor("life") void meldrite$setAmbientTick(int value);
}
