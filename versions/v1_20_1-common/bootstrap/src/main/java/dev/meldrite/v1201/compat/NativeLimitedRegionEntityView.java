package dev.meldrite.v1201.compat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.Painting;
import org.bukkit.Art;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Rotation;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.v1_20_R1.CraftArt;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Bukkit interface leases over the existing typed, detached Craft facades. */
final class NativeLimitedRegionEntityView implements InvocationHandler {
    private static final Set<String> READS = Set.of(
            "getLocation", "getX", "getY", "getZ", "getYaw", "getPitch", "getVelocity",
            "getBoundingBox", "getWidth", "getHeight", "getFallDistance", "getType", "getName", "name",
            "getCustomName", "isCustomNameVisible", "hasGravity", "isInvulnerable", "isSilent", "isGlowing",
            "isOnGround", "getTicksLived", "getFireTicks", "getMaxFireTicks", "getFreezeTicks", "getMaxFreezeTicks",
            "isFrozen", "isFreezeTickingLocked", "isVisualFire", "getPortalCooldown", "getScoreboardTags",
            "getPose", "hasFixedPose", "isSneaking", "getSpawnCategory", "getPistonMoveReaction", "getFacing",
            "getEntitySpawnReason", "fromMobSpawner", "isPersistent", "getScoreboardEntryName",
            "getHealth", "getMaxHealth", "getAbsorptionAmount", "hasAI", "getAge", "getAgeLock", "isAdult",
            "canBreed", "getRemoveWhenFarAway", "getCanPickupItems", "isInvisible");
    private static final Set<String> WRITES = Set.of(
            "setVelocity", "setFallDistance", "setRotation", "setCustomName", "setCustomNameVisible",
            "setGravity", "setInvulnerable", "setSilent", "setGlowing", "setFireTicks",
            "setFreezeTicks", "lockFreezeTicks", "setVisualFire", "setPortalCooldown", "addScoreboardTag",
            "removeScoreboardTag", "setHealth", "setMaxHealth", "resetMaxHealth", "setAbsorptionAmount",
            "setAI", "setAge", "setAgeLock", "setBaby", "setAdult", "setBreed", "setRemoveWhenFarAway",
            "setCanPickupItems", "setInvisible", "registerAttribute");
    private static final Set<String> HANGING_READS = Set.of(
            "getAttachedFace", "getArt", "getItem", "getItemDropChance", "getRotation", "isVisible", "isFixed");
    private static final Set<String> HANGING_WRITES = Set.of("setItemDropChance", "setVisible", "setFixed");

    private final NativeLimitedRegionEntities.Entry entry;
    private final CraftEntity facade;
    private final PersistentDataContainer data;

    private NativeLimitedRegionEntityView(NativeLimitedRegionEntities.Entry entry, CraftEntity facade) {
        this.entry = entry;
        this.facade = facade;
        this.data = new DataLease(entry, facade.getPersistentDataContainer());
    }

    static Entity create(NativeLimitedRegionEntities.Entry entry, CraftEntity facade) {
        Set<Class<?>> interfaces = new LinkedHashSet<>();
        for (Class<?> type = facade.getClass(); type != null; type = type.getSuperclass()) {
            for (Class<?> candidate : type.getInterfaces()) collectInterfaces(candidate, interfaces);
        }
        interfaces.add(Entity.class);
        return (Entity) Proxy.newProxyInstance(CraftEntity.class.getClassLoader(), interfaces.toArray(Class<?>[]::new),
                new NativeLimitedRegionEntityView(entry, facade));
    }

    private static void collectInterfaces(Class<?> type, Set<Class<?>> interfaces) {
        if (Modifier.isPublic(type.getModifiers()) && type.getName().startsWith("org.bukkit.")
                && !type.getName().startsWith("org.bukkit.craftbukkit.")) interfaces.add(type);
        for (Class<?> parent : type.getInterfaces()) collectInterfaces(parent, interfaces);
    }

    static NativeLimitedRegionEntities.Entry entry(Entity entity) {
        if (entity == null || !Proxy.isProxyClass(entity.getClass())) return null;
        InvocationHandler handler = Proxy.getInvocationHandler(entity);
        return handler instanceof NativeLimitedRegionEntityView view ? view.entry : null;
    }

    @Override public Object invoke(Object proxy, Method method, Object[] arguments) {
        entry.readable();
        String name = method.getName();
        Object[] args = arguments == null ? new Object[0] : arguments;
        if (entry.entity instanceof HangingEntity hanging && name.equals("setFacingDirection")) {
            boolean accepted = access(true, () -> setFacing(hanging, (BlockFace) args[0],
                    args.length == 2 && (Boolean) args[1]));
            return method.getReturnType() == void.class ? null : accepted;
        }
        if (entry.entity instanceof Painting painting && name.equals("setArt")) {
            return access(true, () -> setArt(painting, (Art) args[0], args.length == 2 && (Boolean) args[1]));
        }
        if (entry.entity instanceof ItemFrame frame) {
            if (name.equals("setItem")) {
                return access(true, () -> {
                    // The detached entity is published with its NBT after generation completes.
                    frame.setItem(CraftItemStack.asNMSCopy((org.bukkit.inventory.ItemStack) args[0]), false);
                    return null;
                });
            }
            if (name.equals("setRotation") && args.length == 1) {
                return access(true, () -> {
                    Rotation rotation = Objects.requireNonNull((Rotation) args[0], "rotation");
                    ((dev.meldrite.v1201.hook.ItemFrameEntityPaperAccessMixin) frame)
                            .meldrite$setRotation(rotation.ordinal(), false);
                    return null;
                });
            }
        }
        switch (name) {
            case "equals": return proxy == args[0] || entry(args[0] instanceof Entity other ? other : null) == entry;
            case "hashCode": return entry.uuid.hashCode();
            case "toString": return "LimitedRegionEntity[" + entry.uuid + "]";
            case "getUniqueId": return entry.uuid;
            case "getEntityId": return entry.delegate.identity().nativeId();
            case "getWorld": return entry.session.world();
            case "isValid": return !entry.deleted && !entry.entity.isRemoved() && entry.entity.isAlive();
            case "isDead": return entry.deleted || entry.entity.isRemoved() || !entry.entity.isAlive();
            case "getPersistentDataContainer": return data;
            case "getPassengers":
                return entry.entity.getPassengers().stream().map(entry.session::related).toList();
            case "getPassenger": return entry.session.related(entry.entity.getFirstPassenger());
            case "getVehicle": return entry.session.related(entry.entity.getVehicle());
            case "isInsideVehicle": return entry.entity.isPassenger();
            case "isEmpty": return !entry.entity.isVehicle();
            case "remove": entry.session.remove(entry); return null;
            case "teleport": return teleport(args);
            case "getAttribute":
                AttributeInstance attribute = (AttributeInstance) delegate(method, args, false);
                return attribute == null ? null : new AttributeLease(entry, attribute);
            case "customName":
                return delegate(method, args, args.length != 0);
            default:
                if (entry.entity instanceof HangingEntity) {
                    if (HANGING_READS.contains(name)) return delegate(method, args, false);
                    if (HANGING_WRITES.contains(name)) return delegate(method, args, true);
                }
                if (READS.contains(name)) return delegate(method, args, false);
                if (WRITES.contains(name)) {
                    if (name.equals("setHealth") && ((Number) args[0]).floatValue() <= 0) {
                        throw new UnsupportedOperationException("GENERATION_ENTITY_DEATH_REQUIRES_REMOVE");
                    }
                    return delegate(method, args, true);
                }
                throw new UnsupportedOperationException("GENERATION_ENTITY_OPERATION_UNSUPPORTED " + method.toGenericString());
        }
    }

    private boolean setFacing(HangingEntity entity, BlockFace face, boolean force) {
        Objects.requireNonNull(face, "face");
        if (entity instanceof LeashFenceKnotEntity) {
            if (face != BlockFace.SELF) throw new IllegalArgumentException("Leash hitch has no direction");
            return force || entry.session.survives(entity);
        }
        Direction direction;
        try {
            direction = Direction.valueOf(face.name());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Invalid hanging face: " + face, invalid);
        }
        if (!(entity instanceof ItemFrame) && direction.getAxis() == Direction.Axis.Y) {
            throw new IllegalArgumentException("Invalid hanging face: " + face);
        }
        Direction previous = entity.direction;
        boolean accepted = false;
        try {
            entity.setDirection(direction);
            accepted = force || entry.session.survives(entity);
            return accepted;
        } finally {
            if (!accepted) entity.setDirection(previous);
        }
    }

    private boolean setArt(Painting entity, Art art, boolean force) {
        var variant = CraftArt.BukkitToNotch(Objects.requireNonNull(art, "art"));
        var previous = entity.getVariant();
        boolean accepted = false;
        try {
            entity.setVariant(variant);
            entity.setDirection(entity.direction);
            accepted = force || entry.session.survives(entity);
            return accepted;
        } finally {
            if (!accepted) {
                entity.setVariant(previous);
                entity.setDirection(entity.direction);
            }
        }
    }

    private Object teleport(Object[] arguments) {
        for (Object argument : arguments) {
            if (argument instanceof io.papermc.paper.entity.TeleportFlag[] flags && flags.length != 0) {
                throw new UnsupportedOperationException("GENERATION_ENTITY_TELEPORT_FLAGS_UNSUPPORTED");
            }
        }
        Location location;
        if (arguments[0] instanceof Entity target) {
            NativeLimitedRegionEntities.Entry destination = entry(target);
            if (destination == null || destination.session != entry.session) {
                throw new IllegalArgumentException("GENERATION_ENTITY_FOREIGN_TELEPORT_TARGET");
            }
            destination.readable();
            location = target.getLocation();
        } else {
            location = Objects.requireNonNull((Location) arguments[0], "location").clone();
        }
        return entry.session.move(entry, location);
    }

    private Object delegate(Method method, Object[] arguments, boolean write) {
        return access(write, () -> call(method, arguments));
    }

    private <T> T access(boolean write, Supplier<T> action) {
        if (write) entry.writable();
        return entry.session.operation(() -> {
            long revision = entry.revision;
            T result = action.get();
            entry.readable();
            if (entry.revision != revision) throw new IllegalStateException("GENERATION_ENTITY_REENTRANT_FACADE_CHANGE");
            if (write) {
                entry.writable();
                entry.revision++;
            }
            return result;
        });
    }

    private Object call(Method method, Object[] arguments) {
        try {
            return method.invoke(facade, arguments);
        } catch (InvocationTargetException problem) {
            Throwable cause = problem.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException("GENERATION_ENTITY_FACADE_CALLBACK_FAILED", cause);
        } catch (IllegalAccessException problem) {
            throw new IllegalStateException("GENERATION_ENTITY_FACADE_ACCESS_FAILED", problem);
        }
    }

    private static final class AttributeLease implements AttributeInstance {
        private final NativeLimitedRegionEntities.Entry entry;
        private final AttributeInstance attribute;

        AttributeLease(NativeLimitedRegionEntities.Entry entry, AttributeInstance attribute) {
            this.entry = entry;
            this.attribute = attribute;
        }

        private <T> T read(Supplier<T> action) {
            entry.readable();
            return entry.session.operation(() -> {
                long revision = entry.revision;
                T value = action.get();
                entry.readable();
                if (entry.revision != revision) throw new IllegalStateException("GENERATION_ENTITY_REENTRANT_ATTRIBUTE_CHANGE");
                return value;
            });
        }

        private void write(Runnable action) {
            entry.writable();
            entry.session.operation(() -> {
                long revision = entry.revision;
                action.run();
                entry.writable();
                if (entry.revision != revision) throw new IllegalStateException("GENERATION_ENTITY_REENTRANT_ATTRIBUTE_CHANGE");
                entry.revision++;
                return null;
            });
        }

        @Override public Attribute getAttribute() { return read(attribute::getAttribute); }
        @Override public double getBaseValue() { return read(attribute::getBaseValue); }
        @Override public void setBaseValue(double value) { write(() -> attribute.setBaseValue(value)); }
        @Override public Collection<AttributeModifier> getModifiers() { return read(() -> List.copyOf(attribute.getModifiers())); }
        @Override public void addModifier(AttributeModifier modifier) { write(() -> attribute.addModifier(modifier)); }
        @Override public void addTransientModifier(AttributeModifier modifier) {
            entry.writable();
            throw new UnsupportedOperationException("GENERATION_ENTITY_TRANSIENT_ATTRIBUTE_CANNOT_PERSIST");
        }
        @Override public void removeModifier(AttributeModifier modifier) { write(() -> attribute.removeModifier(modifier)); }
        @Override public double getValue() { return read(attribute::getValue); }
        @Override public double getDefaultValue() { return read(attribute::getDefaultValue); }
    }

    private static final class DataLease implements PersistentDataContainer {
        private final NativeLimitedRegionEntities.Entry entry;
        private final CraftPersistentDataContainer original;

        DataLease(NativeLimitedRegionEntities.Entry entry, CraftPersistentDataContainer original) {
            this.entry = entry;
            this.original = original;
        }

        private <T> T access(boolean write, Function<CraftPersistentDataContainer, T> action) {
            entry.readable();
            if (write) entry.writable();
            return entry.session.operation(() -> {
                long revision = entry.revision;
                CompoundTag before = original.toTagCompound().copy();
                CraftPersistentDataContainer copy = new CraftPersistentDataContainer(
                        original.getTagsCloned(), original.getDataTagTypeRegistry());
                T result = action.apply(copy);
                entry.readable();
                if (entry.revision != revision || !before.equals(original.toTagCompound())) {
                    throw new IllegalStateException("GENERATION_ENTITY_PDC_CHANGED_DURING_CALLBACK");
                }
                if (write) {
                    entry.writable();
                    var replacement = copy.getTagsCloned();
                    original.clear();
                    original.putAll(replacement);
                    entry.revision++;
                }
                return result;
            });
        }

        @Override public <T, Z> void set(NamespacedKey key, PersistentDataType<T, Z> type, Z value) {
            access(true, copy -> { copy.set(key, type, value); return null; });
        }
        @Override public <T, Z> boolean has(NamespacedKey key, PersistentDataType<T, Z> type) {
            return access(false, copy -> copy.has(key, type));
        }
        @Override public boolean has(NamespacedKey key) { return access(false, copy -> copy.has(key)); }
        @Override public <T, Z> Z get(NamespacedKey key, PersistentDataType<T, Z> type) {
            return access(false, copy -> copy.get(key, type));
        }
        @Override public <T, Z> Z getOrDefault(NamespacedKey key, PersistentDataType<T, Z> type, Z defaultValue) {
            return access(false, copy -> copy.getOrDefault(key, type, defaultValue));
        }
        @Override public Set<NamespacedKey> getKeys() { return access(false, copy -> Set.copyOf(copy.getKeys())); }
        @Override public void remove(NamespacedKey key) {
            access(true, copy -> { copy.remove(key); return null; });
        }
        @Override public boolean isEmpty() { return access(false, CraftPersistentDataContainer::isEmpty); }
        @Override public PersistentDataAdapterContext getAdapterContext() {
            entry.readable();
            return () -> {
                entry.readable();
                return new CraftPersistentDataContainer(original.getDataTagTypeRegistry());
            };
        }
        @Override public byte[] serializeToBytes() throws IOException {
            try {
                return access(false, copy -> {
                    try { return copy.serializeToBytes(); }
                    catch (IOException problem) { throw new UncheckedIOException(problem); }
                });
            } catch (UncheckedIOException problem) {
                throw problem.getCause();
            }
        }
        @Override public void readFromBytes(byte[] bytes, boolean clear) throws IOException {
            try {
                access(true, copy -> {
                    try { copy.readFromBytes(bytes, clear); }
                    catch (IOException problem) { throw new UncheckedIOException(problem); }
                    return null;
                });
            } catch (UncheckedIOException problem) {
                throw problem.getCause();
            }
        }
    }
}
