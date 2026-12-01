package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntitySpawnEvents;
import dev.meldrite.v1201.compat.NativeEntitySpawner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.spongepowered.asm.mixin.Mixin;

/** Routes server-world insertion through native Bukkit event and cancellation semantics. */
@Mixin(ServerLevel.class)
public abstract class ServerWorldSpawnReasonMixin {
    @WrapMethod(method = "addDuringTeleport", require = 1)
    private void meldrite$transferWithoutSpawn(Entity entity, Operation<Void> original) {
        NativeEntitySpawnEvents.withoutEvent(entity, () -> {
            original.call(entity);
            return true;
        });
    }

    public boolean addFreshEntity(Entity entity, CreatureSpawnEvent.SpawnReason reason) {
        return NativeEntitySpawner.addNative((ServerLevel) (Object) this, entity, reason);
    }
}
