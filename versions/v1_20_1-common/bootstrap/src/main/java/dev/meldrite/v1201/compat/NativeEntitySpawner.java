package dev.meldrite.v1201.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Consumer;

/** Bukkit creation rules followed by one native, cancellable insertion boundary. */
public final class NativeEntitySpawner {
    private NativeEntitySpawner() {}

    public static org.bukkit.entity.EntityType type(Class<? extends org.bukkit.entity.Entity> requested) {
        if (requested == null) throw new IllegalArgumentException("Entity class cannot be null");
        if (org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity.class.isAssignableFrom(requested)) {
            throw new IllegalArgumentException("Use a Bukkit entity class instead of its CraftBukkit implementation: " + requested.getName());
        }
        Class<?> concrete = requested;
        if (concrete == org.bukkit.entity.AbstractArrow.class || concrete == org.bukkit.entity.TippedArrow.class) concrete = org.bukkit.entity.Arrow.class;
        else if (concrete == org.bukkit.entity.AbstractHorse.class) concrete = org.bukkit.entity.Horse.class;
        else if (concrete == org.bukkit.entity.Fireball.class) concrete = org.bukkit.entity.LargeFireball.class;
        else if (concrete == org.bukkit.entity.SplashPotion.class || concrete == org.bukkit.entity.LingeringPotion.class) concrete = org.bukkit.entity.ThrownPotion.class;
        else if (concrete == org.bukkit.entity.Minecart.class) concrete = org.bukkit.entity.minecart.RideableMinecart.class;
        for (var type : org.bukkit.entity.EntityType.values()) {
            // A generic Mod facade class does not select a unique native registration.
            if (NativeEntityTypeProjection.extended(type)) continue;
            if (type.getEntityClass() == concrete) { validateType(type); return type; }
        }
        throw new IllegalArgumentException("Cannot spawn an entity for " + requested.getName());
    }

    public static void validateType(org.bukkit.entity.EntityType type) {
        if (type == null || type == org.bukkit.entity.EntityType.UNKNOWN || type == org.bukkit.entity.EntityType.PLAYER
                || type == org.bukkit.entity.EntityType.FISHING_HOOK) {
            throw new IllegalArgumentException("Cannot spawn entity type " + type);
        }
        if (NativeEntityTypeProjection.extended(type) && !type.isSpawnable()) {
            throw new IllegalArgumentException("Native entity type cannot be summoned: " + type.getKey());
        }
    }

    public static Entity create(ServerLevel world, Location location, org.bukkit.entity.EntityType type,
            Class<? extends org.bukkit.entity.Entity> requestedClass, boolean randomizeData) {
        NativeEntityExtensions.requireThread(world);
        return create(world, world, location, type, requestedClass, randomizeData);
    }

    static Entity createInRegion(net.minecraft.world.level.WorldGenLevel access, Location location,
            org.bukkit.entity.EntityType type, Class<? extends org.bukkit.entity.Entity> requestedClass, boolean randomizeData) {
        NativeLimitedRegionEntities.requireCreationAccess(access);
        return create(access.getLevel(), access, location, type, requestedClass, randomizeData);
    }

    private static Entity create(ServerLevel world, net.minecraft.world.level.ServerLevelAccessor access,
            Location location, org.bukkit.entity.EntityType type,
            Class<? extends org.bukkit.entity.Entity> requestedClass, boolean randomizeData) {
        validateType(type);
        var key = type.getKey();
        var nativeType = NativeEntityTypeProjection.nativeType(type);
        if (!nativeType.requiredFeatures().isSubsetOf(world.enabledFeatures())) {
            throw new IllegalArgumentException("Entity type is not enabled: " + key);
        }
        BlockPos position = BlockPos.containing(location.getX(), location.getY(), location.getZ());
        Entity entity = switch (type) {
            case DROPPED_ITEM -> {
                // Bukkit's generic Item spawn starts with stone, which the consumer may replace.
                var item = new ItemEntity(world, location.getX(), location.getY(), location.getZ(), new ItemStack(Items.STONE));
                item.setDefaultPickUpDelay();
                yield item;
            }
            case EXPERIENCE_ORB -> new net.minecraft.world.entity.ExperienceOrb(world, location.getX(), location.getY(), location.getZ(), 0);
            case PRIMED_TNT -> new net.minecraft.world.entity.item.PrimedTnt(world, location.getX(), location.getY(), location.getZ(), null);
            case FALLING_BLOCK -> fallingBlock(world, location, access.getBlockState(position));
            case FIREWORK -> {
                var rocket = new net.minecraft.world.entity.projectile.FireworkRocketEntity(world, location.getX(), location.getY(), location.getZ(), new ItemStack(Items.FIREWORK_ROCKET));
                if (!randomizeData) {
                    rocket.setDeltaMovement(0, 0.05, 0);
                    ((dev.meldrite.v1201.hook.FireworkRocketEntityAccess) rocket).meldrite$setLifeTime(16);
                }
                yield rocket;
            }
            case EVOKER_FANGS -> new net.minecraft.world.entity.projectile.EvokerFangs(world, location.getX(), location.getY(), location.getZ(),
                    (float) Math.toRadians(location.getYaw()), 0, null);
            case LEASH_HITCH -> access instanceof net.minecraft.world.level.WorldGenLevel generation && access != world
                    ? NativeLimitedRegionHangingPlacement.create(generation, position, type, randomizeData)
                    : new net.minecraft.world.entity.decoration.LeashFenceKnotEntity(world, position);
            case PAINTING, ITEM_FRAME, GLOW_ITEM_FRAME -> access instanceof net.minecraft.world.level.WorldGenLevel generation && access != world
                    ? NativeLimitedRegionHangingPlacement.create(generation, position, type, randomizeData)
                    : hanging(world, position, type, randomizeData);
            default -> nativeType.create(world);
        };
        if (entity == null) throw new IllegalArgumentException("Native entity factory cannot create " + key);
        if (entity.getType() != nativeType) {
            entity.discard();
            throw new IllegalStateException("NATIVE_ENTITY_FACTORY_TYPE_MISMATCH: " + key);
        }
        // Hanging constructors anchor to a block; preserve their computed attachment position.
        if (!(entity instanceof HangingEntity)) {
            float yaw = location.getYaw(), pitch = location.getPitch();
            if (type == org.bukkit.entity.EntityType.ARROW || type == org.bukkit.entity.EntityType.SPECTRAL_ARROW
                    || type == org.bukkit.entity.EntityType.TRIDENT || type == org.bukkit.entity.EntityType.ENDER_PEARL
                    || type == org.bukkit.entity.EntityType.THROWN_EXP_BOTTLE || type == org.bukkit.entity.EntityType.ENDER_CRYSTAL
                    || type == org.bukkit.entity.EntityType.LIGHTNING) { yaw = 0; pitch = 0; }
            entity.moveTo(location.getX(), location.getY(), location.getZ(), yaw, pitch);
            if (entity instanceof LivingEntity living) living.setYHeadRot(location.getYaw());
        }
        if (entity instanceof AbstractHurtingProjectile projectile) {
            var direction = location.getDirection();
            projectile.xPower = direction.getX() * 0.1;
            projectile.yPower = direction.getY() * 0.1;
            projectile.zPower = direction.getZ() * 0.1;
        }
        if (entity instanceof ThrownPotion potion) {
            var item = new ItemStack(requestedClass == org.bukkit.entity.LingeringPotion.class ? Items.LINGERING_POTION : Items.SPLASH_POTION);
            potion.setItem(PotionUtils.setPotion(item, Potions.WATER));
        }
        if (entity instanceof net.minecraft.world.entity.projectile.Arrow arrow && requestedClass == org.bukkit.entity.TippedArrow.class) {
            arrow.setEffectsFromItem(PotionUtils.setPotion(new ItemStack(Items.TIPPED_ARROW), Potions.WATER));
        }
        if (!randomizeData && (entity instanceof ItemEntity || entity instanceof net.minecraft.world.entity.ExperienceOrb
                || entity instanceof net.minecraft.world.entity.item.PrimedTnt)) entity.setDeltaMovement(Vec3.ZERO);
        return entity;
    }

    public static FallingBlockEntity fallingBlock(ServerLevel world, Location location, net.minecraft.world.level.block.state.BlockState state) {
        // The native constructor preserves the state and never removes the source block.
        var falling = new FallingBlockEntity(world, location.getX(), location.getY(), location.getZ(), state);
        falling.time = 1;
        return falling;
    }

    /**
     * Implements Paper's native LevelWriter insertion path. A null reason deliberately bypasses
     * Bukkit spawn events (for example, native transfers); non-null reasons use the same
     * cancellable event projection as Bukkit spawns. Only the supplied entity is inserted.
     */
    public static boolean addNative(ServerLevel world, Entity entity, CreatureSpawnEvent.SpawnReason reason) {
        java.util.Objects.requireNonNull(world, "world");
        java.util.Objects.requireNonNull(entity, "entity");
        NativeEntityExtensions.requireThread(world);
        if (entity.isRemoved()) return false;
        if (reason != null) {
            if (!NativeEntitySpawnEvents.dispatch(entity, NativeEntityExtensions.bukkit(entity), reason, org.bukkit.Bukkit.getPluginManager())) {
                discardWithPassengers(entity);
                return false;
            }
        }
        return NativeEntitySpawnEvents.withoutEvent(entity, () -> world.addFreshEntity(entity));
    }

    private static Entity hanging(ServerLevel world, BlockPos position, org.bukkit.entity.EntityType type, boolean randomize) {
        boolean frame = type != org.bukkit.entity.EntityType.PAINTING;
        Direction facing = Direction.NORTH;
        boolean attached = false;
        Direction[] supports = frame ? new Direction[]{Direction.EAST, Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.UP, Direction.DOWN}
                : new Direction[]{Direction.EAST, Direction.NORTH, Direction.WEST, Direction.SOUTH};
        for (var support : supports) {
            var state = world.getBlockState(position.relative(support));
            if (!state.isRedstoneConductor(world, position.relative(support)) && !(state.getBlock() instanceof net.minecraft.world.level.block.DiodeBlock)) continue;
            HangingEntity candidate = frame ? new ItemFrame(world, position, support.getOpposite())
                    : new Painting(world, position, support.getOpposite(), BuiltInRegistries.PAINTING_VARIANT.getHolder(net.minecraft.world.entity.decoration.PaintingVariants.KEBAB).orElseThrow());
            if (!candidate.survives()) continue;
            facing = support.getOpposite(); attached = true; break;
        }
        if (type == org.bukkit.entity.EntityType.GLOW_ITEM_FRAME) return new net.minecraft.world.entity.decoration.GlowItemFrame(world, position, facing);
        if (type == org.bukkit.entity.EntityType.ITEM_FRAME) return new ItemFrame(world, position, facing);
        if (randomize && attached) {
            var randomized = Painting.create(world, position, facing);
            if (randomized.isPresent()) return randomized.get();
        }
        return new Painting(world, position, facing, BuiltInRegistries.PAINTING_VARIANT.getHolder(net.minecraft.world.entity.decoration.PaintingVariants.KEBAB).orElseThrow());
    }

    public static <T extends org.bukkit.entity.Entity> T add(ServerLevel world, Entity entity, T api,
            CreatureSpawnEvent.SpawnReason reason, boolean randomizeData, Consumer<T> consumer, PluginManager events) {
        NativeEntityExtensions.requireThread(world);
        if (reason == null) throw new IllegalArgumentException("Spawn reason cannot be null");
        if (randomizeData && entity instanceof Mob mob) {
            NativeMobInitialization.finalizeSpawn(mob, world, world.getCurrentDifficultyAt(entity.blockPosition()),
                    net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
        }
        if (consumer != null) consumer.accept(api);
        // The consumer may remove the detached entity itself.
        if (entity.isRemoved()) return api;
        if (!NativeEntitySpawnEvents.dispatch(entity, api, reason, events)) { discardWithPassengers(entity); return api; }
        // Native insertion installs the tracker and keeps every entity's original native identity.
        var members = entity.getSelfAndPassengers().toList();
        for (var member : members) {
            if (member != entity) {
                var passengerApi = NativeEntityExtensions.bukkit(member);
                if (!NativeEntitySpawnEvents.dispatch(member, passengerApi, reason, events)) { discardWithPassengers(entity); return api; }
            }
        }
        for (var member : members) {
            if (!NativeEntitySpawnEvents.withoutEvent(member, () -> world.addFreshEntity(member))) { discardWithPassengers(entity); break; }
        }
        return api;
    }

    static org.bukkit.event.Event spawnEvent(org.bukkit.entity.Entity api, CreatureSpawnEvent.SpawnReason reason) {
        if (api instanceof org.bukkit.entity.LivingEntity living) return new CreatureSpawnEvent(living, reason);
        if (api instanceof org.bukkit.entity.Item item) return new org.bukkit.event.entity.ItemSpawnEvent(item);
        if (api instanceof org.bukkit.entity.Projectile projectile) return new org.bukkit.event.entity.ProjectileLaunchEvent(projectile);
        if (api instanceof org.bukkit.entity.Vehicle vehicle) return new org.bukkit.event.vehicle.VehicleCreateEvent(vehicle);
        if (api instanceof org.bukkit.entity.LightningStrike lightning) {
            var cause = switch (reason) {
                case COMMAND -> org.bukkit.event.weather.LightningStrikeEvent.Cause.COMMAND;
                case CUSTOM -> org.bukkit.event.weather.LightningStrikeEvent.Cause.CUSTOM;
                case SPAWNER -> org.bukkit.event.weather.LightningStrikeEvent.Cause.SPAWNER;
                default -> org.bukkit.event.weather.LightningStrikeEvent.Cause.UNKNOWN;
            };
            return new org.bukkit.event.weather.LightningStrikeEvent(lightning.getWorld(), lightning, cause);
        }
        return new org.bukkit.event.entity.EntitySpawnEvent(api);
    }

    static void discardWithPassengers(Entity entity) {
        var members = entity.getSelfAndPassengers().toList();
        for (var member : members) if (!member.isRemoved()) member.discard();
    }
}
