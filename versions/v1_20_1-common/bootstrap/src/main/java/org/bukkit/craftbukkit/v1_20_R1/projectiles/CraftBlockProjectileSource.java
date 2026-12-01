package org.bukkit.craftbukkit.v1_20_R1.projectiles;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.core.BlockSourceImpl;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownExperienceBottle;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

public class CraftBlockProjectileSource implements org.bukkit.projectiles.BlockProjectileSource {
    private final DispenserBlockEntity dispenserBlock;
    public CraftBlockProjectileSource(DispenserBlockEntity dispenser) { dispenserBlock = java.util.Objects.requireNonNull(dispenser); }
    @Override public org.bukkit.block.Block getBlock() { return org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock.at(dispenserBlock.getLevel(), dispenserBlock.getBlockPos()); }
    @Override public <T extends Projectile> T launchProjectile(Class<? extends T> projectile) { return launchProjectile(projectile, null, null); }
    @Override public <T extends Projectile> T launchProjectile(Class<? extends T> projectile, Vector velocity) { return launchProjectile(projectile, velocity, null); }
    @SuppressWarnings("unchecked")
    @Override public <T extends Projectile> T launchProjectile(Class<? extends T> type, Vector velocity, org.bukkit.util.Consumer<T> consumer) {
        java.util.Objects.requireNonNull(type, "projectile");
        if (!(dispenserBlock.getLevel() instanceof ServerLevel world) || !world.getServer().isSameThread()) throw new IllegalStateException("Projectile launch requires the server thread");
        if (world.getBlockState(dispenserBlock.getBlockPos()).getBlock() != net.minecraft.world.level.block.Blocks.DISPENSER || world.getBlockEntity(dispenserBlock.getBlockPos()) != dispenserBlock) throw new IllegalStateException("Block is no longer this dispenser");
        var pointer = new BlockSourceImpl(world, dispenserBlock.getBlockPos());
        var pos = DispenserBlock.getDispensePosition(pointer);
        var facing = pointer.getBlockState().getValue(DispenserBlock.FACING);
        net.minecraft.world.entity.projectile.Projectile launch;
        if (Snowball.class.isAssignableFrom(type)) launch = new net.minecraft.world.entity.projectile.Snowball(world, pos.x(), pos.y(), pos.z());
        else if (Egg.class.isAssignableFrom(type)) launch = new ThrownEgg(world, pos.x(), pos.y(), pos.z());
        else if (EnderPearl.class.isAssignableFrom(type)) launch = new ThrownEnderpearl(EntityType.ENDER_PEARL, world);
        else if (ThrownExpBottle.class.isAssignableFrom(type)) launch = new ThrownExperienceBottle(world, pos.x(), pos.y(), pos.z());
        else if (ThrownPotion.class.isAssignableFrom(type)) {
            var potion = new net.minecraft.world.entity.projectile.ThrownPotion(world, pos.x(), pos.y(), pos.z());
            potion.setItem(new net.minecraft.world.item.ItemStack(LingeringPotion.class.isAssignableFrom(type) ? net.minecraft.world.item.Items.LINGERING_POTION : net.minecraft.world.item.Items.SPLASH_POTION));
            launch = potion;
        } else if (AbstractArrow.class.isAssignableFrom(type)) {
            net.minecraft.world.entity.projectile.AbstractArrow arrow = SpectralArrow.class.isAssignableFrom(type) ? new net.minecraft.world.entity.projectile.SpectralArrow(world, pos.x(), pos.y(), pos.z()) : new Arrow(world, pos.x(), pos.y(), pos.z());
            if (TippedArrow.class.isAssignableFrom(type) && arrow instanceof Arrow tipped) {
                var potion = (dev.meldrite.v1201.hook.ArrowEntityAccess) tipped;
                potion.meldrite$setPotion(net.minecraft.world.item.alchemy.Potions.WATER);
                potion.meldrite$initColor();
            }
            arrow.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED;
            launch = arrow;
        } else if (Fireball.class.isAssignableFrom(type)) {
            double x = facing.getStepX() + world.random.nextGaussian() * 0.05;
            double y = facing.getStepY() + world.random.nextGaussian() * 0.05;
            double z = facing.getStepZ() + world.random.nextGaussian() * 0.05;
            launch = SmallFireball.class.isAssignableFrom(type) ? new net.minecraft.world.entity.projectile.SmallFireball(world, pos.x(), pos.y(), pos.z(), x, y, z)
                    : WitherSkull.class.isAssignableFrom(type) ? new net.minecraft.world.entity.projectile.WitherSkull(EntityType.WITHER_SKULL, world)
                    : new LargeFireball(EntityType.FIREBALL, world);
            var fireball = (AbstractHurtingProjectile) launch;
            double length = Math.sqrt(x * x + y * y + z * z);
            fireball.xPower = x / length * 0.1;
            fireball.yPower = y / length * 0.1;
            fireball.zPower = z / length * 0.1;
        } else throw new IllegalArgumentException("Projectile not supported: " + type.getName());
        launch.setPos(pos.x(), pos.y(), pos.z());
        if (launch instanceof AbstractHurtingProjectile) launch.setPos(pos.x() + facing.getStepX() * 0.3,
                pos.y() + facing.getStepY() * 0.3, pos.z() + facing.getStepZ() * 0.3);
        ((dev.meldrite.v1201.compat.NativeProjectileSource) launch).meldrite$setSource(this);
        float speed = 1.1f, spread = 6;
        if (launch instanceof net.minecraft.world.entity.projectile.ThrownPotion || launch instanceof ThrownExperienceBottle) { speed *= 1.25f; spread *= 0.5f; }
        launch.shoot(facing.getStepX(), facing.getStepY() + 0.1, facing.getStepZ(), speed, spread);
        if (velocity != null) { velocity.checkFinite(); launch.setDeltaMovement(velocity.getX(), velocity.getY(), velocity.getZ()); }
        T result = (T) NativeEntityExtensions.bukkit(launch);
        if (!type.isInstance(result)) throw new IllegalArgumentException("Projectile not supported: " + type.getName());
        if (consumer != null) consumer.accept(result);
        if (!world.addFreshEntity(launch)) throw new IllegalStateException("Projectile spawn was rejected");
        return result;
    }
}
