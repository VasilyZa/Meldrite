package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownPotion.class)
public abstract class PotionExtinguishEventsMixin {
    @Inject(method = "dowseFire", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void meldrite$extinguish(BlockPos pos, CallbackInfo callback) {
        var potion = (ThrownPotion) (Object) this;
        BlockState before = potion.level().getBlockState(pos);
        BlockState after;
        if (before.is(BlockTags.FIRE)) after = Blocks.AIR.defaultBlockState();
        else if (AbstractCandleBlock.isLit(before)) after = before.setValue(AbstractCandleBlock.LIT, false);
        else if (CampfireBlock.isLitCampfire(before)) after = before.setValue(CampfireBlock.LIT, false);
        else return;
        if (!NativeEntityBlockEvents.change(potion, potion.level(), pos, before, after).unchanged()) callback.cancel();
    }
}
