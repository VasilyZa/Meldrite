package dev.meldrite.v1201.compat;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.event.entity.EntityPortalEnterEvent;

/** Publishes portal contact before the native portal timer or dimension change starts. */
public final class NativePortalEnterEvents {
    private static final ThreadLocal<Set<Entity>> ACTIVE = new ThreadLocal<>();

    private NativePortalEnterEvents() { }

    public static boolean enter(Entity entity, Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel world) || !NativeEntityExtensions.eventsAvailable()) return true;
        NativeEntityExtensions.requireThread(world);
        if (entity.isRemoved() || entity.level() != world) return false;
        if (EntityPortalEnterEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        var watch = NativeNaturalBlockState.watch(world, pos, null);
        if (watch == null || watch.before() != state) return false;
        var position = entity.position();
        Set<Entity> active = ACTIVE.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            ACTIVE.set(active);
        }
        if (!active.add(entity)) return false;
        try {
            var event = new EntityPortalEnterEvent(NativeEntityExtensions.bukkit(entity),
                    new Location(watch.facade(), pos.getX(), pos.getY(), pos.getZ()));
            Bukkit.getPluginManager().callEvent(event);
            return !entity.isRemoved() && entity.level() == world && entity.position().equals(position)
                    && watch.unchanged() && entity.canChangeDimensions();
        } finally {
            active.remove(entity);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
