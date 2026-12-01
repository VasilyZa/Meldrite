package dev.meldrite.v1201.compat;

import com.destroystokyo.paper.entity.Pathfinder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftMob;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;

/** Projects the native navigation path and node evaluator directly. */
public final class NativePathfinder implements Pathfinder {
    private final CraftMob mob;
    public NativePathfinder(CraftMob mob) { this.mob = java.util.Objects.requireNonNull(mob); }
    @Override public Mob getEntity() { return mob; }
    @Override public void stopPathfinding() { mob.requireWritable(); mob.getHandle().getNavigation().stop(); }
    @Override public boolean hasPath() { Path path = mob.getHandle().getNavigation().getPath(); return path != null && !path.isDone(); }
    @Override public PathResult getCurrentPath() { Path path = mob.getHandle().getNavigation().getPath(); return path == null || path.isDone() ? null : new Result(path); }
    @Override public PathResult findPath(Location location) { java.util.Objects.requireNonNull(location).checkFinite(); if (location.getWorld() != mob.getWorld()) throw new IllegalArgumentException("PATH_IN_DIFFERENT_WORLD"); mob.requireWritable(); var path = mob.getHandle().getNavigation().createPath(location.getX(), location.getY(), location.getZ(), 0); return path == null ? null : new Result(path); }
    @Override public PathResult findPath(LivingEntity target) { if (!(target instanceof CraftLivingEntity craft) || craft.getWorld() != mob.getWorld()) throw new IllegalArgumentException("FOREIGN_PATH_TARGET"); mob.requireWritable(); var path = mob.getHandle().getNavigation().createPath(craft.getHandle(), 0); return path == null ? null : new Result(path); }
    @Override public boolean moveTo(PathResult path, double speed) { if (!(path instanceof NativePathfinder.Result result) || result.world() != mob.getWorld()) throw new IllegalArgumentException("FOREIGN_PATH_RESULT"); if (!Double.isFinite(speed) || speed < 0) throw new IllegalArgumentException("Invalid path speed"); mob.requireWritable(); return mob.getHandle().getNavigation().moveTo(result.path, speed); }
    @Override public boolean canOpenDoors() { return mob.getHandle().getNavigation().getNodeEvaluator().canOpenDoors(); }
    @Override public void setCanOpenDoors(boolean value) { mob.requireWritable(); mob.getHandle().getNavigation().getNodeEvaluator().setCanOpenDoors(value); }
    @Override public boolean canPassDoors() { return mob.getHandle().getNavigation().getNodeEvaluator().canPassDoors(); }
    @Override public void setCanPassDoors(boolean value) { mob.requireWritable(); mob.getHandle().getNavigation().getNodeEvaluator().setCanPassDoors(value); }
    @Override public boolean canFloat() { return mob.getHandle().getNavigation().getNodeEvaluator().canFloat(); }
    @Override public void setCanFloat(boolean value) { mob.requireWritable(); mob.getHandle().getNavigation().getNodeEvaluator().setCanFloat(value); }
    private final class Result implements PathResult {
        private final Path path;
        private Result(Path path) { this.path = path; }
        private org.bukkit.World world() { return mob.getWorld(); }
        private Location location(Node node) { return node == null ? null : new Location(world(), node.x, node.y, node.z); }
        @Override public List<Location> getPoints() { var points = new ArrayList<Location>(path.getNodeCount()); for (int index = 0; index < path.getNodeCount(); index++) points.add(location(path.getNode(index))); return points; }
        @Override public int getNextPointIndex() { return path.getNextNodeIndex(); }
        @Override public Location getNextPoint() { return path.isDone() ? null : location(path.getNextNode()); }
        @Override public Location getFinalPoint() { return location(path.getEndNode()); }
    }
}
