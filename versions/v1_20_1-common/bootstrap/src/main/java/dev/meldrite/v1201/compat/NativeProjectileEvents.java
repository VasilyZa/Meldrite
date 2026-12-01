package dev.meldrite.v1201.compat;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.event.entity.ProjectileHitEvent;

/** Coordinates collision decisions while retaining the native projectile dispatch. */
public final class NativeProjectileEvents {
    public record Impact(HitResult hit, Level world, Vec3 position, int tick,
                         boolean cancelled, boolean valid) { }

    private static final ThreadLocal<Set<Projectile>> ACTIVE = new ThreadLocal<>();

    private NativeProjectileEvents() { }

    /** Called after the loader's native impact decision and before its accepted collision. */
    public static boolean prepare(Projectile projectile, HitResult hit) {
        var state = (NativeProjectileImpactAccess) projectile;
        state.meldrite$pendingImpact(null);
        if (hit.getType() == HitResult.Type.MISS || projectile.level().isClientSide
                || !NativeEntityExtensions.eventsAvailable()
                || ProjectileHitEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        NativeEntityExtensions.requireThread(projectile);
        if (projectile.isRemoved()) return false;
        Set<Projectile> active = ACTIVE.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            ACTIVE.set(active);
        }
        if (!active.add(projectile)) return false;
        try {
            Level world = projectile.level();
            Vec3 position = projectile.position();
            int tick = projectile.tickCount;
            Entity target = hit instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
            Vec3 targetPosition = target == null ? null : target.position();
            var blockHit = hit instanceof BlockHitResult block ? block : null;
            var blockBefore = blockHit == null ? null : world.getBlockState(blockHit.getBlockPos());
            var block = blockHit == null ? null : NativeEntityExtensions.world(
                    (net.minecraft.server.level.ServerLevel) world).getBlockAt(
                    blockHit.getBlockPos().getX(), blockHit.getBlockPos().getY(), blockHit.getBlockPos().getZ());
            var event = new ProjectileHitEvent((org.bukkit.entity.Projectile) NativeEntityExtensions.bukkit(projectile),
                    target == null ? null : NativeEntityExtensions.bukkit(target), block,
                    blockHit == null ? null : CraftBlock.notchToBlockFace(blockHit.getDirection()));
            Bukkit.getPluginManager().callEvent(event);
            boolean valid = !projectile.isRemoved() && projectile.level() == world
                    && projectile.position().equals(position) && projectile.tickCount == tick
                    && (target == null || !target.isRemoved() && target.level() == world
                        && target.position().equals(targetPosition))
                    && (blockHit == null || world.getBlockState(blockHit.getBlockPos()) == blockBefore);
            state.meldrite$pendingImpact(new Impact(hit, world, position, tick, event.isCancelled(), valid));
            // Block collisions retain their native movement and disposal. The block callback is gated separately.
            return valid && (blockHit != null || !event.isCancelled());
        } finally {
            active.remove(projectile);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }

    public static void collide(Projectile projectile, HitResult hit, Runnable original) {
        var state = (NativeProjectileImpactAccess) projectile;
        Impact previous = state.meldrite$pendingImpact();
        try {
            boolean prepared = previous != null && previous.hit() == hit && previous.tick() == projectile.tickCount;
            boolean accepted = prepared
                    ? previous.valid() && projectile.level() == previous.world()
                        && projectile.position().equals(previous.position())
                        && (hit.getType() == HitResult.Type.BLOCK || !previous.cancelled())
                    : prepare(projectile, hit);
            if (accepted) original.run();
        } finally {
            state.meldrite$pendingImpact(previous != null && previous.hit() != hit ? previous : null);
        }
    }

    public static void finish(Projectile projectile, HitResult hit) {
        var state = (NativeProjectileImpactAccess) projectile;
        Impact pending = state.meldrite$pendingImpact();
        if (pending != null && pending.hit() == hit) state.meldrite$pendingImpact(null);
    }

    public static boolean allowBlockCallback(Projectile projectile, BlockHitResult hit) {
        Impact impact = ((NativeProjectileImpactAccess) projectile).meldrite$pendingImpact();
        if (impact == null || impact.hit() != hit || impact.tick() != projectile.tickCount) return true;
        return impact.valid() && !impact.cancelled() && projectile.level() == impact.world()
                && projectile.position().equals(impact.position());
    }
}
