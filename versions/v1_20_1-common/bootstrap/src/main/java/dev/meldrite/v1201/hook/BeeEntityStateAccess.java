package dev.meldrite.v1201.hook;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Bee.class)
public interface BeeEntityStateAccess extends dev.meldrite.v1201.compat.NativeBeeState {
    @Accessor("hivePos") void meldrite$hive(BlockPos pos);
    @Accessor("stayOutOfHiveCountdown") int meldrite$hiveDelay();
    @Accessor("numCropsGrownSincePollination") int meldrite$crops();
    @Accessor("numCropsGrownSincePollination") void meldrite$crops(int value);
    @Accessor("ticksWithoutNectarSinceExitingHive") int meldrite$pollinationTicks();
    @Accessor("ticksWithoutNectarSinceExitingHive") void meldrite$pollinationTicks(int value);
    @Invoker("setHasNectar") void meldrite$nectar(boolean value);
    @Invoker("setHasStung") void meldrite$stung(boolean value);
    @Invoker("isRolling") boolean meldrite$isRolling();
    @Invoker("setRolling") void meldrite$rolling(boolean value);
}
