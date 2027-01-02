package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Level.class)
public abstract class PaperWorldExtensionsMixin implements WorldBukkitAccess {
    @Unique private volatile CraftWorld meldrite$bukkitWorld;

    @Unique private int meldrite$entityRemovals;
    @Unique private boolean meldrite$uncertainEntityCount;

    @Override public void meldrite$beginEntityRemoval() { meldrite$entityRemovals++; }
    @Override public void meldrite$endEntityRemoval(boolean possiblyStale) {
        meldrite$uncertainEntityCount |= possiblyStale;
        meldrite$entityRemovals--;
    }
    @Override public boolean meldrite$canCountVisibleEntities() {
        return meldrite$entityRemovals == 0 && !meldrite$uncertainEntityCount;
    }

    @Override public CraftWorld meldrite$getBukkitWorld() {
        return meldrite$bukkitWorld;
    }

    @Override public void meldrite$setBukkitWorld(CraftWorld world) {
        meldrite$bukkitWorld = java.util.Objects.requireNonNull(world, "world");
    }

    public CraftWorld getWorld() {
        if (!((Object) this instanceof ServerLevel world)) throw new IllegalStateException("NOT_SERVER_WORLD");
        CraftWorld current = meldrite$bukkitWorld;
        if (current == null) {
            current = NativeEntityExtensions.world(world);
            meldrite$bukkitWorld = current;
        }
        return current;
    }
}
