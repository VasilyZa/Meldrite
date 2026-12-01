package dev.meldrite.v1201.compat;
import dev.meldrite.v1201.hook.AllayEntityPaperAccessMixin;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.allay.Allay;
import org.bukkit.event.entity.CreatureSpawnEvent;
public final class NativeAllayBehavior {
    private NativeAllayBehavior() {}
    public static Allay duplicate(Allay original) {
        NativeEntityExtensions.requireThread(original);
        var duplicate = EntityType.ALLAY.create(original.level()); if (duplicate == null) return null;
        duplicate.moveTo(original.position()); duplicate.setPersistenceRequired();
        ((AllayEntityPaperAccessMixin) duplicate).meldrite$resetCooldown(); ((AllayEntityPaperAccessMixin) original).meldrite$resetCooldown();
        if (NativeEntityExtensions.eventsAvailable()) {
            if (!NativeEntitySpawnEvents.dispatch(duplicate, NativeEntityExtensions.bukkit(duplicate),
                    CreatureSpawnEvent.SpawnReason.DUPLICATION, org.bukkit.Bukkit.getPluginManager())) return null;
        }
        if (!NativeEntitySpawnEvents.withoutEvent(duplicate, () -> original.level().addFreshEntity(duplicate))) return null;
        return duplicate;
    }
}
