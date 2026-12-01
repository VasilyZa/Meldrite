package org.bukkit.craftbukkit.v1_20_R1.block;

import dev.meldrite.v1201.compat.NativeBlockEntityPersistentDataAccess;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.persistence.PersistentDataContainer;

/** Snapshot-backed Bukkit state for native block entities. */
public class CraftBlockEntityState<T extends BlockEntity> extends CraftBlockState implements TileState {
    protected final T tileEntity;
    protected final T snapshot;
    private final CompoundTag unhandledItemData = new CompoundTag();

    @SuppressWarnings("unchecked")
    public CraftBlockEntityState(ServerLevel world, BlockPos position, BlockState state, T tileEntity, boolean useSnapshot) {
        super(world, position, state);
        this.tileEntity = Objects.requireNonNull(tileEntity, "tileEntity");
        if (useSnapshot) {
            CompoundTag nbt = tileEntity.saveWithFullMetadata().copy();
            BlockEntity copy = BlockEntity.loadStatic(position, state, nbt);
            if (copy == null || copy.getClass() != tileEntity.getClass()) {
                throw new IllegalStateException("Cannot create block entity snapshot for " + tileEntity.getType());
            }
            this.snapshot = (T) copy;
            copyPersistentData(tileEntity, this.snapshot);
        } else {
            this.snapshot = tileEntity;
        }
    }

    public T getTileEntity() { return tileEntity; }
    public T getSnapshot() { return snapshot; }
    public void preserveUnhandledItemData(CompoundTag original) {
        CompoundTag serialized = snapshot.saveWithoutMetadata();
        for (String key : original.getAllKeys()) if (!serialized.contains(key)) unhandledItemData.put(key, original.get(key).copy());
    }
    public CompoundTag getSnapshotNBT() {
        CompoundTag result = unhandledItemData.copy();
        result.merge(snapshot.saveWithoutMetadata());
        return result;
    }
    public BlockPos getPosition() { return position; }
    protected T liveTile() {
        if (generationRegion != null) {
            generationRegion.getHandle();
            return snapshot;
        }
        if (!isPlaced()) return snapshot;
        requireLiveWorld();
        BlockEntity live = world.getBlockEntity(position);
        if (live == null || live.getClass() != tileEntity.getClass()) throw new IllegalStateException("Block entity has been replaced");
        @SuppressWarnings("unchecked") T result = (T) live;
        return result;
    }
    protected void requirePlaced() {
        if (!isPlaced()) throw new IllegalStateException("BlockState is not placed in a world");
        requireLiveWorld();
        if (!world.getServer().isSameThread()) throw new IllegalStateException("ASYNC_BLOCK_WRITE");
    }

    @Override public PersistentDataContainer getPersistentDataContainer() {
        return ((NativeBlockEntityPersistentDataAccess) snapshot).meldrite$getPersistentDataContainer();
    }

    @Override public boolean isSnapshot() { return snapshot != tileEntity; }

    @Override public boolean update(boolean force, boolean applyPhysics) {
        if (generationRegion != null) return super.update(force, applyPhysics);
        if (!super.update(force, applyPhysics)) return false;
        if (!isPlaced()) return true;
        BlockEntity live = world.getBlockEntity(position);
        if (live == null || live.getClass() != tileEntity.getClass()) return true;
        if (live != snapshot) {
            live.load(snapshot.saveWithoutMetadata().copy());
            copyPersistentData(snapshot, live);
        }
        live.setChanged();
        BlockState current = world.getBlockState(position);
        world.sendBlockUpdated(position, current, current, 3);
        return true;
    }

    private static void copyPersistentData(BlockEntity from, BlockEntity to) {
        if (from instanceof NativeBlockEntityPersistentDataAccess source
                && to instanceof NativeBlockEntityPersistentDataAccess target) {
            target.meldrite$loadPersistentData(source.meldrite$getPersistentDataContainer().toTagCompound().copy());
        }
    }
}
