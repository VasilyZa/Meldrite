package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.ForgeEntityTeleport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** Observes the boolean insertion result beneath Forge's void teleport entry point. */
@Mixin(ServerLevel.class)
public abstract class EntityTeleportInsertionMixin {
    @WrapMethod(method = "addEntity(Lnet/minecraft/world/entity/Entity;)Z", require = 1)
    private boolean meldrite$insertTransferredEntity(Entity entity, Operation<Boolean> original) {
        return ForgeEntityTeleport.insert((ServerLevel) (Object) this, entity, original);
    }
}
