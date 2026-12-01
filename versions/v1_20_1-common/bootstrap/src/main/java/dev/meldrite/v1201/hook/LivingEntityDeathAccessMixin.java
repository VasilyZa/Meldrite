package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeDeathAccess;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityDeathAccessMixin extends NativeDeathAccess {
    @Override
    @Accessor("dead")
    boolean meldrite$isDeathStarted();

    @Override
    @Accessor("dead")
    void meldrite$setDeathStarted(boolean value);
}
