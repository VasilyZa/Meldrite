package io.papermc.paper.chunk.system.entity;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

/** Paper lookup ABI backed by the world's native index and insertion lifecycle. */
public final class EntityLookup implements net.minecraft.world.level.entity.LevelEntityGetter<Entity> {
    private final ServerLevel world;
    private final net.minecraft.world.level.entity.LevelEntityGetter<Entity> nativeLookup;
    public EntityLookup(ServerLevel world, net.minecraft.world.level.entity.LevelEntityGetter<Entity> nativeLookup) {
        this.world = Objects.requireNonNull(world);
        this.nativeLookup = Objects.requireNonNull(nativeLookup);
    }
    public boolean addNewEntity(Entity entity) {
        NativeEntityExtensions.requireThread(world);
        Objects.requireNonNull(entity);
        if (entity.level() != world || entity.isRemoved()) return false;
        return world.addFreshEntity(entity);
    }
    @Override public Entity get(int id) { return nativeLookup.get(id); }
    @Override public Entity get(UUID uuid) { return nativeLookup.get(uuid); }
    @Override public Iterable<Entity> getAll() { return nativeLookup.getAll(); }
    @Override public <U extends Entity> void get(EntityTypeTest<Entity, U> filter, AbortableIterationConsumer<U> consumer) {
        nativeLookup.get(filter, consumer);
    }
    @Override public void get(AABB box, Consumer<Entity> consumer) {
        nativeLookup.get(box, consumer);
    }
    @Override public <U extends Entity> void get(EntityTypeTest<Entity, U> filter, AABB box, AbortableIterationConsumer<U> consumer) {
        nativeLookup.get(filter, box, consumer);
    }
}
