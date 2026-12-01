package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.vehicle.MinecartTNT;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecartTNT.class)
public interface TntMinecartEntityPaperStateMixin extends dev.meldrite.v1201.compat.TntMinecartNativeAccess {
    @Override @Accessor("fuse") int meldrite$getFuseTicks();
    @Override @Accessor("fuse") void meldrite$setFuseTicks(int value);
}
