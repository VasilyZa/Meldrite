package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.hook.OcelotEntityPaperAccessMixin;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;

/** Identity and ownership checks across synchronous animal event callbacks. */
final class NativeAnimalState {
    private final LivingEntity entity;
    private final Level world;
    private final UUID owner;
    private final boolean tame;
    private final boolean tracked;

    NativeAnimalState(LivingEntity entity) {
        this.entity = entity;
        this.world = entity.level();
        this.owner = owner(entity);
        this.tame = tame(entity);
        this.tracked = NativeEntityExtensions.state(entity).meldrite$isTracked();
    }

    boolean valid() {
        return entity.level() == world && entity.isAlive() && !entity.isRemoved()
                && (!tracked || NativeEntityExtensions.state(entity).meldrite$isTracked())
                && Objects.equals(owner, owner(entity)) && tame == tame(entity);
    }

    private static UUID owner(LivingEntity entity) {
        if (entity instanceof TamableAnimal animal) return animal.getOwnerUUID();
        if (entity instanceof AbstractHorse horse) return horse.getOwnerUUID();
        return null;
    }

    private static boolean tame(LivingEntity entity) {
        if (entity instanceof TamableAnimal animal) return animal.isTame();
        if (entity instanceof AbstractHorse horse) return horse.isTamed();
        return entity instanceof Ocelot && ((OcelotEntityPaperAccessMixin) entity).meldrite$isTrusting();
    }
}
