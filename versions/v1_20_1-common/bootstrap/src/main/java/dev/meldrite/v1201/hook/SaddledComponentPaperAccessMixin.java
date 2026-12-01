package dev.meldrite.v1201.hook;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.ItemBasedSteering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(ItemBasedSteering.class)
public interface SaddledComponentPaperAccessMixin {
    @Accessor("boosting") boolean meldrite$isBoosting();
    @Accessor("boosting") void meldrite$setBoosting(boolean value);
    @Accessor("boostTime") int meldrite$currentBoostTime();
    @Accessor("boostTime") void meldrite$currentBoostTime(int value);
    @Accessor("entityData") SynchedEntityData meldrite$tracker();
    @Accessor("boostTimeAccessor") EntityDataAccessor<Integer> meldrite$boostTime();
    @Invoker("boostTimeTotal") int meldrite$maximumBoostTime();
}
