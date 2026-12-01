package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeProjectileSource;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Projectile.class)
public abstract class ProjectileSourceMixin implements NativeProjectileSource {
    @Unique private org.bukkit.projectiles.ProjectileSource meldrite$source;
    @Unique private BlockPos meldrite$blockSource;
    @Override public org.bukkit.projectiles.ProjectileSource meldrite$getSource() {
        if (meldrite$source == null && meldrite$blockSource != null) {
            var tile = ((Projectile) (Object) this).level().getBlockEntity(meldrite$blockSource);
            if (tile instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser) meldrite$source = new org.bukkit.craftbukkit.v1_20_R1.projectiles.CraftBlockProjectileSource(dispenser);
        }
        return meldrite$source;
    }
    @Override public void meldrite$setSource(org.bukkit.projectiles.ProjectileSource value) {
        meldrite$source = value;
        meldrite$blockSource = value instanceof org.bukkit.projectiles.BlockProjectileSource block ? new BlockPos(block.getBlock().getX(), block.getBlock().getY(), block.getBlock().getZ()) : null;
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo callback) { if (meldrite$blockSource != null) nbt.putLong("Paper.BlockProjectileSource", meldrite$blockSource.asLong()); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo callback) {
        meldrite$source = null; meldrite$blockSource = nbt.contains("Paper.BlockProjectileSource") ? BlockPos.of(nbt.getLong("Paper.BlockProjectileSource")) : null;
    }
}
