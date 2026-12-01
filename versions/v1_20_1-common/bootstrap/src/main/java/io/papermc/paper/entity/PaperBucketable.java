package io.papermc.paper.entity;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;

public interface PaperBucketable extends Bucketable {
    net.minecraft.world.entity.animal.Bucketable getHandle();
    @Override default boolean isFromBucket() { return getHandle().fromBucket(); }
    @Override default void setFromBucket(boolean fromBucket) { NativeEntityExtensions.requireThread((net.minecraft.world.entity.Entity) getHandle()); getHandle().setFromBucket(fromBucket); }
    @Override default org.bukkit.inventory.ItemStack getBaseBucketItem() { return CraftItemStack.asBukkitCopy(getHandle().getBucketItemStack()); }
    @Override default org.bukkit.Sound getPickupSound() {
        var id = getHandle().getPickupSound().getLocation();
        return org.bukkit.Registry.SOUNDS.get(new org.bukkit.NamespacedKey(id.getNamespace(), id.getPath()));
    }
}
