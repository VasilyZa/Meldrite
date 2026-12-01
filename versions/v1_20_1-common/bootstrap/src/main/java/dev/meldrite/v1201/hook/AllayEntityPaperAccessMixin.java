package dev.meldrite.v1201.hook;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.animal.allay.Allay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Allay.class)
public interface AllayEntityPaperAccessMixin {
    @Accessor("duplicationCooldown") long meldrite$cooldown();
    @Accessor("duplicationCooldown") void meldrite$cooldown(long ticks);
    @Accessor("jukeboxPos") BlockPos meldrite$jukebox();
    @Accessor("jukeboxPos") void meldrite$jukebox(BlockPos pos);
    @Accessor("DATA_CAN_DUPLICATE") static EntityDataAccessor<Boolean> meldrite$canDuplicate() { throw new AssertionError(); }
    @Invoker("canDuplicate") boolean meldrite$canDuplicateNow();
    @Invoker("resetDuplicationCooldown") void meldrite$resetCooldown();
    @Invoker("duplicateAllay") void meldrite$duplicate();
    @Invoker("mobInteract") net.minecraft.world.InteractionResult meldrite$interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand);
}
