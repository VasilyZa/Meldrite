package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityBreakDoorEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Entity-owned block decisions after native platform approval and before mutation. */
public final class NativeEntityBlockEvents {
    private enum Kind { CHANGE, FORM, BREAK_DOOR, INTERACT }
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    public record Change(boolean allowed, BlockState state, NativeNaturalBlockState.Watch observation,
            Entity entity, Vec3 position) {
        public boolean entityCurrent() {
            return observation == null || !entity.isRemoved() && entity.level() == observation.world()
                    && entity.position().equals(position);
        }

        public boolean unchanged() {
            return allowed && entityCurrent() && (observation == null || observation.unchanged());
        }

        public boolean applied() {
            return allowed && entityCurrent() && (observation == null || observation.applied(state));
        }
    }

    private NativeEntityBlockEvents() { }

    public static Change change(Entity entity, Level level, BlockPos pos, BlockState before, BlockState proposed) {
        return decide(Kind.CHANGE, entity, level, pos, before, proposed, 3, null, null);
    }

    public static Change change(Entity entity, Level level, BlockPos pos, BlockState before, BlockState proposed,
            BlockPos source, BlockState sourceState) {
        return decide(Kind.CHANGE, entity, level, pos, before, proposed, 3, source, sourceState);
    }

    public static Change form(Entity entity, Level level, BlockPos pos, BlockState proposed, int flags) {
        return decide(Kind.FORM, entity, level, pos, null, proposed, flags, null, null);
    }

    public static Change breakDoor(Entity entity, Level level, BlockPos pos, BlockState proposed) {
        return decide(Kind.BREAK_DOOR, entity, level, pos, null, proposed, 3, null, null);
    }

    public static Change interact(Entity entity, Level level, BlockPos pos, BlockState before) {
        return decide(Kind.INTERACT, entity, level, pos, before, before, 3, null, null);
    }

    private static Change decide(Kind kind, Entity entity, Level level, BlockPos pos, BlockState before,
            BlockState proposed, int flags, BlockPos source, BlockState sourceState) {
        if (!NativeNaturalBlockEvents.enabled(level)) return new Change(true, proposed, null, entity, null);
        ServerLevel world = (ServerLevel) level;
        NativeEntityExtensions.requireThread(world);
        if (entity.isRemoved() || entity.level() != world) return new Change(false, proposed, null, entity, null);
        var watch = NativeNaturalBlockState.watch(world, pos, source);
        Vec3 position = entity.position();
        if (watch == null || before != null && watch.before() != before
                || sourceState != null && watch.sourceState() != sourceState) {
            return new Change(false, proposed, watch, entity, position);
        }
        Target key = new Target(world, pos.immutable());
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        if (!active.add(key)) return new Change(false, proposed, watch, entity, position);
        try {
            var bukkitEntity = NativeEntityExtensions.bukkit(entity);
            var block = watch.facade().getBlockAt(pos.getX(), pos.getY(), pos.getZ());
            boolean allowed;
            BlockState accepted = proposed;
            if (kind == Kind.FORM) {
                var snapshot = new CraftBlockState(world, pos, watch.before());
                snapshot.setFlag(flags);
                snapshot.setBlockData(CraftBlockData.fromData(proposed));
                var event = new EntityBlockFormEvent(bukkitEntity, block, snapshot);
                Bukkit.getPluginManager().callEvent(event);
                allowed = !event.isCancelled();
                accepted = snapshot.getHandle();
            } else if (kind == Kind.INTERACT) {
                org.bukkit.event.Cancellable event;
                if (bukkitEntity instanceof org.bukkit.entity.Player player) {
                    var interaction = new PlayerInteractEvent(player, Action.PHYSICAL, null, block,
                            BlockFace.SELF, EquipmentSlot.HAND);
                    Bukkit.getPluginManager().callEvent(interaction);
                    event = interaction;
                } else {
                    var interaction = new EntityInteractEvent(bukkitEntity, block);
                    Bukkit.getPluginManager().callEvent(interaction);
                    event = interaction;
                }
                allowed = !event.isCancelled();
            } else {
                EntityChangeBlockEvent event = kind == Kind.BREAK_DOOR
                        ? new EntityBreakDoorEvent((org.bukkit.entity.LivingEntity) bukkitEntity, block, CraftBlockData.fromData(proposed))
                        : new EntityChangeBlockEvent(bukkitEntity, block, CraftBlockData.fromData(proposed));
                Bukkit.getPluginManager().callEvent(event);
                allowed = !event.isCancelled();
            }
            return new Change(allowed, accepted, watch, entity, position);
        } finally {
            active.remove(key);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
