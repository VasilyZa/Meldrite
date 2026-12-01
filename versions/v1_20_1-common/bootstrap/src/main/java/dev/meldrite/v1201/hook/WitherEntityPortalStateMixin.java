package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeWitherState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WitherBoss.class)
public abstract class WitherEntityPortalStateMixin extends Monster implements NativeWitherState {
    @Unique private boolean meldrite$canTravelThroughPortals;
    protected WitherEntityPortalStateMixin(EntityType<? extends Monster> type, Level world) { super(type, world); }
    @Override public void meldrite$setCanTravelThroughPortals(boolean value) { meldrite$canTravelThroughPortals = value; }
    @Inject(method = "canChangeDimensions", at = @At("HEAD"), cancellable = true)
    private void meldrite$portalState(CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(meldrite$canTravelThroughPortals && super.canChangeDimensions());
    }
}
