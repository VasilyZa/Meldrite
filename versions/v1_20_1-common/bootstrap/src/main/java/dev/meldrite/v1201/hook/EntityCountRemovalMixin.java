package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Entity.class)
public abstract class EntityCountRemovalMixin {
    @WrapMethod(method = "setRemoved", require = 1)
    private void meldrite$countEntityRemoval(Entity.RemovalReason reason, Operation<Void> original) {
        var entity = (Entity) (Object) this;
        if (!(entity.level() instanceof ServerLevel world) || !world.getServer().isSameThread()) {
            original.call(reason);
            return;
        }
        var lookup = ((ServerWorldPaperAccessMixin) world).meldrite$entityLookup();
        if (lookup.get(entity.getId()) != entity) {
            original.call(reason);
            return;
        }
        var count = (WorldBukkitAccess) world;
        // Native removal marks the entity before unlinking it; synchronous Mod/plugin
        // callbacks in between must still see the same count as a filtered traversal.
        count.meldrite$beginEntityRemoval();
        try { original.call(reason); }
        finally { count.meldrite$endEntityRemoval(entity.isRemoved() && lookup.get(entity.getId()) == entity); }
    }
}
