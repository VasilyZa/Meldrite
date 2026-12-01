package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;

/** Bukkit decisions at the boundaries of the original native explosion operations. */
public final class NativeExplosionEvents {
    public record Prime(float radius, boolean fire, boolean cancelled) { }
    public record Blocks(float yield, boolean cancelled, List<BlockPos> positions) { }
    private record Before(BlockState state, BlockEntity blockEntity) {
        boolean unchanged(ServerLevel world, BlockPos pos) {
            return world.getBlockState(pos) == state && world.getBlockEntity(pos) == blockEntity;
        }
    }

    private static final ThreadLocal<Set<Entity>> PRIMING = new ThreadLocal<>();
    private static final ThreadLocal<BlockSource> BLOCK_SOURCE = new ThreadLocal<>();

    private NativeExplosionEvents() { }

    public static Prime prime(Entity entity, float radius, boolean fire) {
        if (!(entity.level() instanceof ServerLevel world) || !NativeEntityExtensions.eventsAvailable()) {
            return new Prime(radius, fire, false);
        }
        NativeEntityExtensions.requireThread(world);
        Set<Entity> active = PRIMING.get();
        if (active == null) {
            active = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            PRIMING.set(active);
        }
        if (!active.add(entity)) return new Prime(radius, fire, true);
        try {
            boolean removed = entity.isRemoved();
            var position = entity.position();
            var event = new ExplosionPrimeEvent(NativeEntityExtensions.bukkit(entity), radius, fire);
            NativeEntityExtensions.bukkit(entity).getServer().getPluginManager().callEvent(event);
            if (event.isCancelled() || entity.level() != world || entity.isRemoved() != removed
                    || !entity.position().equals(position)) {
                return new Prime(radius, fire, true);
            }
            if (!Float.isFinite(event.getRadius()) || event.getRadius() < 0) {
                throw new IllegalArgumentException("EXPLOSION_EVENT_INVALID_RADIUS");
            }
            return new Prime(event.getRadius(), event.getFire(), false);
        } finally {
            active.remove(entity);
            if (active.isEmpty()) PRIMING.remove();
        }
    }

    public static Blocks blocks(ServerLevel world, Entity source, double x, double y, double z,
            float radius, Explosion.BlockInteraction interaction, List<BlockPos> positions) {
        NativeEntityExtensions.requireThread(world);
        var craftWorld = NativeEntityExtensions.world(world);
        List<Block> candidates = new ArrayList<>();
        Map<BlockPos, Before> snapshots = new HashMap<>();
        for (int index = positions.size() - 1; index >= 0; index--) {
            BlockPos pos = positions.get(index).immutable();
            BlockState state = world.getBlockState(pos);
            if (!state.isAir() && !snapshots.containsKey(pos)) {
                snapshots.put(pos, new Before(state, world.getBlockEntity(pos)));
                candidates.add(craftWorld.getBlockAt(pos.getX(), pos.getY(), pos.getZ()));
            }
        }
        float initialYield = interaction == Explosion.BlockInteraction.DESTROY_WITH_DECAY && radius > 0
                ? 1.0F / radius : 1.0F;
        boolean cancelled;
        float yield;
        List<Block> selected;
        if (source == null) {
            BlockPos origin = BlockPos.containing(x, y, z);
            var block = craftWorld.getBlockAt(origin.getX(), origin.getY(), origin.getZ());
            org.bukkit.block.BlockState exploded = block.getState();
            for (BlockSource scope = BLOCK_SOURCE.get(); scope != null; scope = scope.parent) {
                if (scope.world == world && scope.pos.equals(origin)) {
                    exploded = scope.snapshot;
                    break;
                }
            }
            var event = new BlockExplodeEvent(block, candidates, initialYield, exploded);
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            cancelled = event.isCancelled();
            yield = event.getYield();
            selected = event.blockList();
        } else {
            var event = new EntityExplodeEvent(NativeEntityExtensions.bukkit(source),
                    new Location(craftWorld, x, y, z), candidates, initialYield);
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            cancelled = event.isCancelled();
            yield = event.getYield();
            selected = event.blockList();
        }
        if (cancelled) return new Blocks(initialYield, true, List.of());
        if (!Float.isFinite(yield) || yield < 0) throw new IllegalArgumentException("EXPLOSION_EVENT_INVALID_YIELD");
        Set<BlockPos> accepted = new LinkedHashSet<>();
        for (Block block : selected) {
            if (block == null || block.getWorld() != craftWorld) {
                throw new IllegalArgumentException("EXPLOSION_EVENT_FOREIGN_BLOCK");
            }
            BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
            if (!world.isInWorldBounds(pos)) throw new IllegalArgumentException("EXPLOSION_EVENT_BLOCK_OUT_OF_BOUNDS");
            Before before = snapshots.get(pos);
            if (before != null && !before.unchanged(world, pos)) continue;
            if (world.getBlockState(pos).getBlock() instanceof TntBlock
                    && !NativeTntEvents.allow(world, pos, TNTPrimeEvent.PrimeCause.EXPLOSION,
                            source, source == null ? BlockPos.containing(x, y, z) : null)) continue;
            accepted.add(pos);
        }
        accepted.removeIf(pos -> {
            Before before = snapshots.get(pos);
            return before != null && !before.unchanged(world, pos);
        });
        return new Blocks(yield, false, List.copyOf(accepted));
    }

    /** Retains beds and anchors before their native code removes the exploding block. */
    public static BlockSource source(Level world, BlockPos pos) {
        return new BlockSource(world, pos);
    }

    public static final class BlockSource implements AutoCloseable {
        private final BlockSource parent;
        private final Level world;
        private final BlockPos pos;
        private final org.bukkit.block.BlockState snapshot;

        private BlockSource(Level world, BlockPos pos) {
            this.parent = BLOCK_SOURCE.get();
            this.world = world;
            this.pos = pos.immutable();
            var craftWorld = NativeEntityExtensions.world((ServerLevel) world);
            this.snapshot = craftWorld.getBlockAt(pos.getX(), pos.getY(), pos.getZ()).getState();
            BLOCK_SOURCE.set(this);
        }

        @Override
        public void close() {
            if (parent == null) BLOCK_SOURCE.remove(); else BLOCK_SOURCE.set(parent);
        }
    }
}
