package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({net.minecraft.world.entity.decoration.ArmorStand.class, net.minecraft.world.entity.decoration.ItemFrame.class, net.minecraft.world.entity.boss.enderdragon.EndCrystal.class, net.minecraft.world.entity.item.ItemEntity.class, net.minecraft.world.entity.projectile.ShulkerBullet.class, net.minecraft.world.entity.projectile.AbstractHurtingProjectile.class})
public abstract class NonLivingDamageEventsMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void meldrite$damage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        Entity entity = (Entity) (Object) this;
        if (entity.isRemoved() || entity.level().isClientSide || entity.isInvulnerableTo(source)) return;
        if (entity instanceof net.minecraft.world.entity.decoration.ArmorStand stand && stand.isMarker()) return;
        if (entity instanceof net.minecraft.world.entity.decoration.ItemFrame frame && (((ItemFrameEntityPaperAccessMixin) frame).meldrite$isFixed() || frame.getItem().isEmpty() || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION))) return;
        if (entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal && source.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return;
        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item && (item.getItem().is(net.minecraft.world.item.Items.NETHER_STAR) && source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) || !item.getItem().getItem().canBeHurtBy(source))) return;
        if (entity instanceof net.minecraft.world.entity.projectile.AbstractHurtingProjectile && source.getEntity() == null) return;
        boolean zeroCancels = entity instanceof net.minecraft.world.entity.item.ItemEntity || entity instanceof net.minecraft.world.entity.decoration.ArmorStand;
        if (NativeDamageEvents.nonLiving(entity, source, amount, zeroCancels, entity instanceof net.minecraft.world.entity.decoration.ArmorStand && entity.isInvisible())) callback.setReturnValue(false);
    }
}
