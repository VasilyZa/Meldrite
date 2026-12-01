package dev.meldrite.v1201.compat;

import net.minecraft.world.item.ItemStack;

/** Transient feeding context. Persisted love causes continue to use the native UUID. */
public interface AnimalBreedingAccess {
    ItemStack meldrite$breedItem();
    void meldrite$breedItem(ItemStack item);
    long meldrite$loveRevision();
}
