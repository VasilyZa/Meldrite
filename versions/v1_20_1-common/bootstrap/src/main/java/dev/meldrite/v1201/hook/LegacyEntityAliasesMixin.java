package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

import java.util.UUID;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Common short names used by the 1.17-1.20 NMS player/entity implementations. */
@Mixin(Entity.class)
public abstract class LegacyEntityAliasesMixin {
    public int ae() {
        return ((Entity) (Object) this).getId();
    }

    public SynchedEntityData al() {
        return ((Entity) (Object) this).getEntityData();
    }

    public SynchedEntityData au() {
        return ((Entity) (Object) this).getEntityData();
    }

    public SynchedEntityData ai() { return ((Entity) (Object) this).getEntityData(); }
    public SynchedEntityData an() { return ((Entity) (Object) this).getEntityData(); }
    public SynchedEntityData ap() { return ((Entity) (Object) this).getEntityData(); }
    public SynchedEntityData ar() { return ((Entity) (Object) this).getEntityData(); }
    public SynchedEntityData aC() { return ((Entity) (Object) this).getEntityData(); }
    public SynchedEntityData aD() { return ((Entity) (Object) this).getEntityData(); }
    public SynchedEntityData getDataWatcher() { return ((Entity) (Object) this).getEntityData(); }

    public Vec3 dy() {
        return ((Entity) (Object) this).getDeltaMovement();
    }

    public UUID cG() {
        return ((Entity) (Object) this).getUUID();
    }

    public UUID cs() {
        return ((Entity) (Object) this).getUUID();
    }

    /** Legacy NMS absolute position/rotation helper shared by every entity subtype. */
    public void absSnapTo(double x, double y, double z, float yaw, float pitch) {
        ((Entity) (Object) this).moveTo(x, y, z, yaw, pitch);
    }
}
