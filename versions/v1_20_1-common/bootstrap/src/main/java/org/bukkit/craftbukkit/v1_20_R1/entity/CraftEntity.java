package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;

public class CraftEntity extends dev.meldrite.paper.facade.EntityAdapter implements org.bukkit.projectiles.ProjectileSource {
    @Override public boolean isVisibleByDefault() { return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$isVisibleByDefault(); }
    @Override public void setVisibleByDefault(boolean visible) {
        delegate.requireWritable();
        if (isVisibleByDefault() == visible) return;
        var handle = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(handle).meldrite$setVisibleByDefault(visible);
        if (handle.getServer() != null) for (var viewer : handle.getServer().getPlayerList().getPlayers()) {
            var playerState = ((dev.meldrite.v1201.compat.PaperPlayerAccess) viewer).meldrite$playerState();
            boolean previous = playerState.canSee(handle.getUUID(), !visible);
            playerState.resetVisibility(handle.getUUID());
            if (viewer == handle || previous == visible) continue;
            dev.meldrite.v1201.compat.NativePlayerVisibility.update(viewer, handle, dev.meldrite.v1201.compat.NativePlayerVisibility.canSee(viewer, handle));
            var facade = (org.bukkit.entity.Player) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(viewer);
            getServer().getPluginManager().callEvent(visible ? new org.bukkit.event.player.PlayerShowEntityEvent(facade, this) : new org.bukkit.event.player.PlayerHideEntityEvent(facade, this));
        }
    }
    protected final NativeEntityPort entities;
    private volatile Entity nativeEntity;
    private final dev.meldrite.v1201.compat.NativeLimitedRegionEntities generation;
    private final CraftPersistentDataContainer persistentDataContainer;
    public CraftEntity(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) {
        super(delegate, context);
        this.entities = java.util.Objects.requireNonNull(entities);
        this.nativeEntity = dev.meldrite.v1201.compat.NativeLimitedRegionEntities.constructionEntity(delegate);
        if (this.nativeEntity == null) this.nativeEntity = entities.require(delegate.identity().handle());
        this.generation = dev.meldrite.v1201.compat.NativeLimitedRegionEntities.owner(nativeEntity);
        this.persistentDataContainer = dev.meldrite.v1201.compat.NativeEntityExtensions.state(nativeEntity).meldrite$getPersistentDataContainer();
    }
    protected CraftEntity(CraftEntity projected) {
        this(projected.delegate, projected.context, projected.entities);
    }
    public Entity getHandle() {
        if (generation != null) {
            generation.requireOpen();
            return nativeEntity;
        }
        if (!delegate.valid()) {
            if (!nativeEntity.isRemoved()) throw new IllegalStateException("STALE_CRAFT_ENTITY");
            // Removal keeps the published Bukkit object readable until its world is retired.
            context.world(delegate.identity().world());
        }
        return nativeEntity;
    }
    @Override public org.bukkit.World getWorld() {
        return generation == null ? super.getWorld() : generation.world();
    }
    @Override protected boolean meldrite$schedulerPresent() {
        Entity entity = nativeEntity;
        return !entity.isRemoved() && entity.level() instanceof net.minecraft.server.level.ServerLevel world
                && world.getEntity(entity.getUUID()) == entity;
    }
    /** Replaces the native object while retaining this facade and its plugin state. */
    public void meldrite$rebindNative(Entity replacement) {
        java.util.Objects.requireNonNull(replacement, "replacement");
        if (!nativeEntity.getUUID().equals(replacement.getUUID())) throw new IllegalArgumentException("ENTITY_REBIND_IDENTITY_MISMATCH");
        var handle = entities.project(replacement);
        context.rebindEntity(delegate, handle, replacement.getId(), replacement.getName().getString(), this);
        nativeEntity = replacement;
    }
    public final boolean meldrite$isCurrentFor(FacadeContext expectedContext, Entity entity) {
        return context == expectedContext && nativeEntity == entity && delegate.valid();
    }
    public final boolean meldrite$isCachedFor(FacadeContext expectedContext, Entity entity) {
        return context == expectedContext && nativeEntity == entity;
    }
    @Override public CraftPersistentDataContainer getPersistentDataContainer() { return persistentDataContainer; }
    @Override public org.bukkit.event.entity.EntityDamageEvent getLastDamageCause() { return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$getLastDamageCause(); }
    @Override public void setLastDamageCause(org.bukkit.event.entity.EntityDamageEvent event) { delegate.requireWritable(); dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$setLastDamageCause(event); }
    @Override public void setMetadata(String key, org.bukkit.metadata.MetadataValue value) {
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$setMetadata(
                java.util.Objects.requireNonNull(key, "key"), java.util.Objects.requireNonNull(value, "value"));
    }
    @Override public java.util.List<org.bukkit.metadata.MetadataValue> getMetadata(String key) {
        return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$getMetadata(java.util.Objects.requireNonNull(key, "key"));
    }
    @Override public boolean hasMetadata(String key) {
        return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$hasMetadata(java.util.Objects.requireNonNull(key, "key"));
    }
    @Override public void removeMetadata(String key, org.bukkit.plugin.Plugin plugin) {
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$removeMetadata(
                java.util.Objects.requireNonNull(key, "key"), java.util.Objects.requireNonNull(plugin, "plugin"));
    }
    public void storeBukkitValues(CompoundTag nbt) {
        if (!persistentDataContainer.isEmpty()) nbt.put("BukkitValues", persistentDataContainer.toTagCompound());
    }
    public void readBukkitValues(CompoundTag nbt) {
        if (nbt.contains("BukkitValues", Tag.TAG_COMPOUND)) persistentDataContainer.putAll(nbt.getCompound("BukkitValues"));
    }
    @Override public boolean isValid() { return delegate.valid() && nativeEntity.isAlive() && dev.meldrite.v1201.compat.NativeEntityExtensions.state(nativeEntity).meldrite$isTracked(); }
    @Override public void playEffect(org.bukkit.EntityEffect effect) {
        if (effect == null) throw new IllegalArgumentException("Entity effect cannot be null");
        if (!effect.getApplicable().isInstance(this)) return;
        var entity = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(entity);
        entity.level().broadcastEntityEvent(entity, effect.getData());
    }
    @Override public org.bukkit.Location getLocation() {
        Entity entity = getHandle();
        return new org.bukkit.Location(getWorld(), entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
    }
    @Override public org.bukkit.Location getLocation(org.bukkit.Location location) {
        if (location == null) return null;
        Entity entity = getHandle();
        org.bukkit.World world = getWorld();
        double x = entity.getX(), y = entity.getY(), z = entity.getZ();
        float yaw = entity.getYRot(), pitch = entity.getXRot();
        location.setWorld(world);
        location.setX(x); location.setY(y); location.setZ(z);
        location.setYaw(yaw); location.setPitch(pitch);
        return location;
    }
    @Override public double getX() { return getHandle().getX(); }
    @Override public double getY() { return getHandle().getY(); }
    @Override public double getZ() { return getHandle().getZ(); }
    @Override public float getYaw() { return getHandle().getYRot(); }
    @Override public float getPitch() { return getHandle().getXRot(); }
    @Override public org.bukkit.entity.EntityType getType() {
        return dev.meldrite.v1201.compat.NativeEntityTypeProjection.bukkit(getHandle().getType());
    }
    @Override public org.bukkit.Server getServer() { return context.server(); }
    @Override public String getName() { return getHandle().getName().getString(); }
    @Override public boolean hasGravity() { return !getHandle().isNoGravity(); }
    @Override public void setGravity(boolean gravity) { delegate.requireWritable(); getHandle().setNoGravity(!gravity); }
    @Override public boolean isInvulnerable() { return getHandle().isInvulnerable(); }
    @Override public void setInvulnerable(boolean invulnerable) { delegate.requireWritable(); getHandle().setInvulnerable(invulnerable); }
    @Override public boolean isSilent() { return getHandle().isSilent(); }
    @Override public void setSilent(boolean silent) { delegate.requireWritable(); getHandle().setSilent(silent); }
    @Override public boolean isGlowing() { return getHandle().isCurrentlyGlowing(); }
    @Override public void setGlowing(boolean glowing) { delegate.requireWritable(); getHandle().setGlowingTag(glowing); }
    @Override public boolean isOnGround() { return getHandle().onGround(); }
    @Override public int getTicksLived() { return getHandle().tickCount; }
    @Override public void setTicksLived(int ticks) { if (ticks < 1) throw new IllegalArgumentException("ticks must be positive"); delegate.requireWritable(); getHandle().tickCount = ticks; }
    @Override public int getFireTicks() { return getHandle().getRemainingFireTicks(); }
    @Override public void setFireTicks(int ticks) { delegate.requireWritable(); getHandle().setRemainingFireTicks(ticks); }
    @Override public int getFreezeTicks() { return getHandle().getTicksFrozen(); }
    @Override public void setFreezeTicks(int ticks) { if (ticks < 0) throw new IllegalArgumentException("ticks must be nonnegative"); delegate.requireWritable(); getHandle().setTicksFrozen(ticks); }
    @Override public int getMaxFreezeTicks() { return getHandle().getTicksRequiredToFreeze(); }
    @Override public boolean isFreezeTickingLocked() {
        return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$isFreezeTickingLocked();
    }
    @Override public void lockFreezeTicks(boolean locked) {
        delegate.requireWritable();
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$lockFreezeTicks(locked);
    }
    @Override public boolean isFrozen() { return getHandle().isFullyFrozen(); }
    @Override public boolean isInWater() { return getHandle().isInWater(); }
    @Override public boolean isInLava() { return getHandle().isInLava(); }
    @Override public boolean isInWaterOrRain() { return getHandle().isInWaterOrRain(); }
    @Override public boolean isInWaterOrBubbleColumn() { return getHandle().isInWaterOrBubble(); }
    @Override public boolean isInRain() {
        return ((dev.meldrite.v1201.hook.EntityPaperFlagAccessMixin) (Object) getHandle()).meldrite$isBeingRainedOn();
    }
    @Override public boolean isInBubbleColumn() {
        return ((dev.meldrite.v1201.hook.EntityPaperFlagAccessMixin) (Object) getHandle()).meldrite$isInsideBubbleColumn();
    }
    @Override public boolean isInWaterOrRainOrBubbleColumn() {
        return getHandle().isInWaterOrRain() || isInBubbleColumn();
    }
    @Override public boolean isInPowderedSnow() {
        Entity entity = getHandle();
        return entity.isInPowderSnow || entity.wasInPowderSnow;
    }
    @Override public boolean isUnderWater() { return getHandle().isUnderWater(); }
    @Override public int getMaxFireTicks() { return getHandle().fireImmune() ? 0 : 20; }
    @Override public boolean isVisualFire() { return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$hasVisualFire(); }
    @Override public void setVisualFire(boolean visualFire) {
        delegate.requireWritable();
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$setVisualFire(visualFire);
    }
    @Override public org.bukkit.entity.Pose getPose() {
        return switch (getHandle().getPose()) {
            case CROUCHING -> org.bukkit.entity.Pose.SNEAKING;
            case STANDING -> org.bukkit.entity.Pose.STANDING;
            case FALL_FLYING -> org.bukkit.entity.Pose.FALL_FLYING;
            case SLEEPING -> org.bukkit.entity.Pose.SLEEPING;
            case SWIMMING -> org.bukkit.entity.Pose.SWIMMING;
            case SPIN_ATTACK -> org.bukkit.entity.Pose.SPIN_ATTACK;
            case LONG_JUMPING -> org.bukkit.entity.Pose.LONG_JUMPING;
            case DYING -> org.bukkit.entity.Pose.DYING;
            case CROAKING -> org.bukkit.entity.Pose.CROAKING;
            case USING_TONGUE -> org.bukkit.entity.Pose.USING_TONGUE;
            case SITTING -> org.bukkit.entity.Pose.SITTING;
            case ROARING -> org.bukkit.entity.Pose.ROARING;
            case SNIFFING -> org.bukkit.entity.Pose.SNIFFING;
            case EMERGING -> org.bukkit.entity.Pose.EMERGING;
            case DIGGING -> org.bukkit.entity.Pose.DIGGING;
        };
    }
    @Override public void setPose(org.bukkit.entity.Pose pose, boolean fixed) {
        java.util.Objects.requireNonNull(pose, "pose");
        delegate.requireWritable();
        var nativePose = switch (pose) {
            case SNEAKING -> net.minecraft.world.entity.Pose.CROUCHING;
            case STANDING -> net.minecraft.world.entity.Pose.STANDING;
            case FALL_FLYING -> net.minecraft.world.entity.Pose.FALL_FLYING;
            case SLEEPING -> net.minecraft.world.entity.Pose.SLEEPING;
            case SWIMMING -> net.minecraft.world.entity.Pose.SWIMMING;
            case SPIN_ATTACK -> net.minecraft.world.entity.Pose.SPIN_ATTACK;
            case LONG_JUMPING -> net.minecraft.world.entity.Pose.LONG_JUMPING;
            case DYING -> net.minecraft.world.entity.Pose.DYING;
            case CROAKING -> net.minecraft.world.entity.Pose.CROAKING;
            case USING_TONGUE -> net.minecraft.world.entity.Pose.USING_TONGUE;
            case SITTING -> net.minecraft.world.entity.Pose.SITTING;
            case ROARING -> net.minecraft.world.entity.Pose.ROARING;
            case SNIFFING -> net.minecraft.world.entity.Pose.SNIFFING;
            case EMERGING -> net.minecraft.world.entity.Pose.EMERGING;
            case DIGGING -> net.minecraft.world.entity.Pose.DIGGING;
        };
        getHandle().setPose(nativePose);
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$setFixedPose(fixed);
    }
    @Override public boolean hasFixedPose() { return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$isFixedPose(); }
    @Override public boolean isSneaking() { return getHandle().isCrouching(); }
    @Override public void setSneaking(boolean sneaking) {
        delegate.requireWritable();
        getHandle().setPose(sneaking ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$setFixedPose(false);
    }
    @Override public void setRotation(float yaw, float pitch) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) throw new IllegalArgumentException("Rotation must be finite");
        delegate.requireWritable();
        ((dev.meldrite.v1201.hook.EntityPaperFlagAccessMixin) (Object) getHandle()).meldrite$setRotation(yaw, pitch);
    }
    @Override public org.bukkit.block.BlockFace getFacing() {
        return org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock.notchToBlockFace(getHandle().getMotionDirection());
    }
    @Override public org.bukkit.entity.SpawnCategory getSpawnCategory() {
        return org.bukkit.craftbukkit.util.CraftSpawnCategory.toBukkit(getHandle().getType().getCategory());
    }
    @Override public org.bukkit.block.PistonMoveReaction getPistonMoveReaction() {
        return org.bukkit.block.PistonMoveReaction.getById(getHandle().getPistonPushReaction().ordinal());
    }
    @Override public org.bukkit.Location getOrigin() {
        var origin = ((dev.meldrite.v1201.compat.EntitySpawnReasonAccess) getHandle()).meldrite$origin();
        if (origin == null) return null;
        var originWorld = origin.worldId() == null
                ? getServer().getWorld(new org.bukkit.NamespacedKey(origin.dimension().getNamespace(), origin.dimension().getPath()))
                : getServer().getWorld(origin.worldId());
        var position = origin.position();
        return new org.bukkit.Location(originWorld, position.x, position.y, position.z);
    }
    @Override public org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason getEntitySpawnReason() {
        return ((dev.meldrite.v1201.compat.EntitySpawnReasonAccess) getHandle()).meldrite$spawnReason();
    }
    @Override public boolean fromMobSpawner() {
        return ((dev.meldrite.v1201.compat.EntitySpawnReasonAccess) getHandle()).meldrite$fromMobSpawner();
    }
    @Override public String getScoreboardEntryName() { return getHandle().getScoreboardName(); }
    @Override public Component teamDisplayName() { return adventure(getHandle().getDisplayName()); }
    @Override public boolean isTicking() {
        var entity = getHandle();
        return !entity.isRemoved() && dev.meldrite.v1201.compat.NativeEntityExtensions.state(entity).meldrite$isTracked()
                && ((net.minecraft.server.level.ServerLevel) entity.level()).isPositionEntityTicking(entity.blockPosition());
    }
    @Override public java.util.Set<org.bukkit.entity.Player> getTrackedPlayers() {
        var entity = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(entity);
        var world = (net.minecraft.server.level.ServerLevel) entity.level();
        var trackers = (dev.meldrite.v1201.hook.PlayerEntityTrackersAccess) world.getChunkSource().chunkMap;
        var tracker = (dev.meldrite.v1201.compat.NativeEntityTrackerAccess) trackers.meldrite$entityTrackers().get(entity.getId());
        if (tracker == null) return java.util.Set.of();
        var players = new java.util.LinkedHashSet<org.bukkit.entity.Player>();
        for (var connection : tracker.meldrite$trackingConnections()) {
            players.add((org.bukkit.entity.Player) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(connection.getPlayer()));
        }
        return java.util.Collections.unmodifiableSet(players);
    }
    @Override public org.bukkit.Sound getSwimSound() {
        return org.bukkit.craftbukkit.v1_20_R1.CraftSound.getBukkit(
                ((dev.meldrite.v1201.hook.EntityPaperFlagAccessMixin) getHandle()).meldrite$swimSound());
    }
    @Override public org.bukkit.Sound getSwimSplashSound() {
        return org.bukkit.craftbukkit.v1_20_R1.CraftSound.getBukkit(
                ((dev.meldrite.v1201.hook.EntityPaperFlagAccessMixin) getHandle()).meldrite$swimSplashSound());
    }
    @Override public org.bukkit.Sound getSwimHighSpeedSplashSound() {
        return org.bukkit.craftbukkit.v1_20_R1.CraftSound.getBukkit(
                ((dev.meldrite.v1201.hook.EntityPaperFlagAccessMixin) getHandle()).meldrite$swimHighSpeedSplashSound());
    }
    @Override public boolean collidesAt(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != getWorld()) return true;
        var entity = getHandle();
        var box = entity.getBoundingBox().move(location.getX() - entity.getX(), location.getY() - entity.getY(), location.getZ() - entity.getZ());
        return !((net.minecraft.world.level.CollisionGetter) entity.level()).noCollision(entity, box);
    }
    @Override public boolean wouldCollideUsing(org.bukkit.util.BoundingBox box) {
        java.util.Objects.requireNonNull(box, "box");
        var nativeBox = new net.minecraft.world.phys.AABB(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
        return !((net.minecraft.world.level.CollisionGetter) getHandle().level()).noCollision(getHandle(), nativeBox);
    }
    @Override public double getHeight() { return getHandle().getBbHeight(); }
    @Override public double getWidth() { return getHandle().getBbWidth(); }
    @Override public float getFallDistance() { return getHandle().fallDistance; }
    @Override public void setFallDistance(float distance) { if (!Float.isFinite(distance)) throw new IllegalArgumentException("Nonfinite fall distance"); delegate.requireWritable(); getHandle().fallDistance = distance; }
    @Override public org.bukkit.util.Vector getVelocity() { var velocity = getHandle().getDeltaMovement(); return new org.bukkit.util.Vector(velocity.x, velocity.y, velocity.z); }
    @Override public void setVelocity(org.bukkit.util.Vector velocity) { java.util.Objects.requireNonNull(velocity).checkFinite(); delegate.requireWritable(); getHandle().setDeltaMovement(velocity.getX(), velocity.getY(), velocity.getZ()); getHandle().hurtMarked = true; }
    @Override public org.bukkit.util.BoundingBox getBoundingBox() { var box = getHandle().getBoundingBox(); return new org.bukkit.util.BoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ); }
    @Override public java.util.List<org.bukkit.entity.Entity> getNearbyEntities(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) throw new IllegalArgumentException("Nonfinite nearby bounds");
        var nativeEntity = getHandle(); dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(nativeEntity);
        var bounds = nativeEntity.getBoundingBox().inflate(x, y, z);
        var result = new java.util.ArrayList<org.bukkit.entity.Entity>();
        for (var entity : nativeEntity.level().getEntities(nativeEntity, bounds, candidate -> true)) {
            result.add(dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity));
        }
        return result;
    }
    private static Component adventure(net.minecraft.network.chat.Component text) {
        return GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(text));
    }
    private static net.minecraft.network.chat.Component nativeText(Component component) {
        return net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(component));
    }
    @Override public Component customName() {
        var name = getHandle().getCustomName();
        return name == null ? null : adventure(name);
    }
    @Override public void customName(Component name) {
        delegate.requireWritable();
        getHandle().setCustomName(name == null ? null : nativeText(name));
    }
    @Override public Component name() { return adventure(getHandle().getName()); }
    @Override public boolean isCustomNameVisible() { return getHandle().isCustomNameVisible(); }
    @Override public void setCustomNameVisible(boolean visible) { delegate.requireWritable(); getHandle().setCustomNameVisible(visible); }
    @Override public String getCustomName() { var name = getHandle().getCustomName(); return name == null ? null : name.getString(); }
    @Override public void setCustomName(String name) { delegate.requireWritable(); getHandle().setCustomName(name == null ? null : net.minecraft.network.chat.Component.literal(name)); }
    @Override public int getPortalCooldown() { return getHandle().getPortalCooldown(); }
    @Override public void setPortalCooldown(int cooldown) { delegate.requireWritable(); getHandle().setPortalCooldown(cooldown); }
    @Override public java.util.Set<String> getScoreboardTags() { return java.util.Set.copyOf(getHandle().getTags()); }
    @Override public boolean addScoreboardTag(String tag) { delegate.requireWritable(); return getHandle().addTag(java.util.Objects.requireNonNull(tag)); }
    @Override public boolean removeScoreboardTag(String tag) { delegate.requireWritable(); return getHandle().removeTag(java.util.Objects.requireNonNull(tag)); }
    @Override public boolean isDead() { return !delegate.valid(); }
    @Override public boolean isPersistent() { return dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$isPersistent(); }
    @Override public void setPersistent(boolean persistent) {
        delegate.requireWritable();
        dev.meldrite.v1201.compat.NativeEntityExtensions.state(getHandle()).meldrite$setPersistent(persistent);
    }
    protected final boolean isRemovedOnServerThread() {
        // Only skip removal once this native instance is gone on the server thread.
        return context.primaryThread() && nativeEntity.isRemoved();
    }
    @Override public void remove() {
        if (!isRemovedOnServerThread()) context.remove(delegate);
    }
    @Override public org.bukkit.entity.Entity getVehicle() {
        Entity vehicle = getHandle().getVehicle();
        return vehicle == null ? null : dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(vehicle);
    }
    @Override public java.util.List<org.bukkit.entity.Entity> getPassengers() {
        return getHandle().getPassengers().stream().map(entity -> (org.bukkit.entity.Entity)
                dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity)).toList();
    }
    @Override public org.bukkit.entity.Entity getPassenger() { return getPassengers().stream().findFirst().orElse(null); }
    @Override public boolean isInsideVehicle() { return getHandle().isPassenger(); }
    @Override public boolean isEmpty() { return !getHandle().isVehicle(); }
    @Override public boolean leaveVehicle() {
        Entity entity = nativeEntity;
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(entity);
        // Native removal already detaches destroyed entities; repeated cleanup has no relationship to change.
        if (!entity.isPassenger()) return false;
        delegate.requireWritable();
        dev.meldrite.v1201.compat.NativeEntityExtensions.dismount(entity, false);
        return !entity.isPassenger();
    }
    @Override public boolean eject() {
        Entity entity = nativeEntity;
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(entity);
        if (!entity.isVehicle()) return false;
        delegate.requireWritable();
        for (Entity passenger : java.util.List.copyOf(entity.getPassengers())) {
            dev.meldrite.v1201.compat.NativeEntityExtensions.dismount(passenger, false);
        }
        return !entity.isVehicle();
    }
    @Override public boolean addPassenger(org.bukkit.entity.Entity passenger) {
        delegate.requireWritable();
        if (!(passenger instanceof CraftEntity craft)) throw new IllegalArgumentException("FOREIGN_ENTITY_FACADE");
        return craft.getHandle().startRiding(getHandle(), true);
    }
    @Override public boolean setPassenger(org.bukkit.entity.Entity passenger) {
        java.util.Objects.requireNonNull(passenger, "passenger");
        eject();
        return addPassenger(passenger);
    }
    @Override public boolean removePassenger(org.bukkit.entity.Entity passenger) {
        Entity entity = nativeEntity;
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(entity);
        if (!(passenger instanceof CraftEntity craft) || craft.nativeEntity.getVehicle() != entity) return false;
        delegate.requireWritable();
        return craft.leaveVehicle();
    }
    @Override public boolean teleport(org.bukkit.Location location) {
        return teleport(location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
    }
    @Override public boolean teleport(org.bukkit.Location location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        return dev.meldrite.v1201.compat.NativeEntityTeleport.teleport(this, location, cause);
    }
    @Override public java.util.concurrent.CompletableFuture<Boolean> teleportAsync(org.bukkit.Location location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        return dev.meldrite.v1201.compat.NativeEntityTeleport.teleportAsync(this, location, cause);
    }
    @Override public boolean teleport(org.bukkit.entity.Entity destination) {
        return teleport(destination, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
    }
    @Override public boolean teleport(org.bukkit.entity.Entity destination, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        java.util.Objects.requireNonNull(destination, "destination");
        return teleport(destination.getLocation(), cause);
    }
    @Override public <T extends org.bukkit.entity.Projectile> T launchProjectile(Class<? extends T> projectile) { throw new UnsupportedOperationException("ENTITY_PROJECTILE_SOURCE_REQUIRES_LIVING_ENTITY"); }
    @Override public <T extends org.bukkit.entity.Projectile> T launchProjectile(Class<? extends T> projectile, org.bukkit.util.Vector velocity) { throw new UnsupportedOperationException("ENTITY_PROJECTILE_SOURCE_REQUIRES_LIVING_ENTITY"); }
    @Override public <T extends org.bukkit.entity.Projectile> T launchProjectile(Class<? extends T> projectile, org.bukkit.util.Vector velocity, org.bukkit.util.Consumer<T> function) { throw new UnsupportedOperationException("ENTITY_PROJECTILE_SOURCE_REQUIRES_LIVING_ENTITY"); }
}
