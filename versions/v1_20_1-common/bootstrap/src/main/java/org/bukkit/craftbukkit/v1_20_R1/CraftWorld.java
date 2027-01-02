package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.craft.WorldDelegate;
import dev.meldrite.craft.WrapperCache;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeWorldPort;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import net.minecraft.server.level.ServerLevel;

public class CraftWorld extends dev.meldrite.paper.facade.WorldAdapter {
    private final NativeWorldPort worlds;
    private final WrapperCache chunks = new WrapperCache();
    private final java.util.List<org.bukkit.generator.BlockPopulator> populators = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile ServerLevel world;
    private volatile org.bukkit.WorldBorder worldBorder;
    private volatile org.bukkit.NamespacedKey cachedKey;
    public CraftWorld(WorldDelegate delegate, FacadeContext context, NativeWorldPort worlds) {
        super(delegate, context);
        this.worlds = java.util.Objects.requireNonNull(worlds);
        this.world = this.worlds.require(delegate.reference().key());
        ((WorldBukkitAccess) this.world).meldrite$setBukkitWorld(this);
    }
    public ServerLevel getHandle() {
        if (!delegate.valid()) throw new IllegalStateException("STALE_CRAFT_WORLD");
        return checkedHandle();
    }
    @Override public org.bukkit.NamespacedKey getKey() {
        var key = cachedKey;
        if (key == null) cachedKey = key = super.getKey();
        return key;
    }
    public final boolean meldrite$isCurrentFor(FacadeContext expectedContext, ServerLevel expectedWorld) {
        // The indexed lookup validates the current generation and rejects ambiguous Bukkit keys.
        return context == expectedContext && world == expectedWorld
                && context.worldByKey(getKey()) == this && checkedHandle() == expectedWorld;
    }
    private ServerLevel checkedHandle() {
        var reference = delegate.reference();
        ServerLevel current = world;
        if (current == null) throw new IllegalStateException("STALE_CRAFT_WORLD");
        var key = reference.key().key();
        var id = current.dimension().location();
        if (!key.registryNamespace().equals("minecraft") || !key.registryPath().equals("dimension")
                || !key.entryNamespace().equals(id.getNamespace()) || !key.entryPath().equals(id.getPath())) {
            throw new IllegalStateException("UNSUPPORTED_CRAFT_WORLD_REBIND");
        }
        ServerLevel canonical;
        try {
            canonical = worlds.require(reference.key());
        } catch (IllegalStateException unloaded) {
            throw new IllegalStateException("STALE_CRAFT_WORLD", unloaded);
        }
        if (canonical != current) throw new IllegalStateException("UNSUPPORTED_CRAFT_WORLD_REBIND");
        return current;
    }
    @Override public java.io.File getWorldFolder() {
        var world = getHandle();
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(world);
        if (owned != null) return owned.folder().toFile();
        return net.minecraft.world.level.dimension.DimensionType.getStorageFolder(world.dimension(),
                world.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).toFile();
    }
    @Override public org.bukkit.generator.ChunkGenerator getGenerator() {
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(getHandle());
        return owned == null ? null : owned.generator();
    }
    @Override public java.util.List<org.bukkit.generator.BlockPopulator> getPopulators() { return populators; }
    @Override public org.bukkit.persistence.PersistentDataContainer getPersistentDataContainer() {
        return dev.meldrite.v1201.compat.NativeWorldPersistentData.get(getHandle());
    }
    @Override public int getPlayerCount() { return getHandle().players().size(); }
    @Override public int getViewDistance() {
        return dev.meldrite.v1201.compat.NativePlayerDistances.worldView(getHandle().getChunkSource().chunkMap);
    }
    @Override public void setViewDistance(int distance) {
        if (distance < 2 || distance > 32) throw new IllegalArgumentException("View distance must be between 2 and 32");
        requireWritable();
        var world = getHandle();
        world.getChunkSource().setViewDistance(distance);
        var packet = new net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket(distance);
        for (var player : world.players()) if (player.connection != null) player.connection.send(packet);
    }
    @Override public int getSimulationDistance() {
        return ((dev.meldrite.v1201.hook.ChunkTicketManagerPaperAccessMixin) getHandle().getChunkSource().chunkMap.getDistanceManager()).meldrite$simulationDistance();
    }
    @Override public void setSimulationDistance(int distance) {
        if (distance < 2 || distance > 32) throw new IllegalArgumentException("Simulation distance must be between 2 and 32");
        requireWritable();
        var world = getHandle();
        world.getChunkSource().setSimulationDistance(distance);
        var packet = new net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket(distance);
        for (var player : world.players()) if (player.connection != null) player.connection.send(packet);
    }
    @Override public org.bukkit.WorldBorder getWorldBorder() {
        getHandle();
        if (worldBorder == null) worldBorder = new CraftWorldBorder(this);
        return worldBorder;
    }
    @Override public org.bukkit.boss.DragonBattle getEnderDragonBattle() {
        var fight = getHandle().getDragonFight();
        return fight == null ? null : new org.bukkit.craftbukkit.v1_20_R1.boss.CraftDragonBattle(fight);
    }
    @Override public boolean hasRaids() { return getHandle().dimensionType().hasRaids(); }
    @Override public java.util.List<org.bukkit.Raid> getRaids() {
        return ((dev.meldrite.v1201.hook.RaidManagerPaperAccessMixin) getHandle().getRaids()).meldrite$raids().values().stream()
                .map(raid -> (org.bukkit.Raid) new CraftRaid(raid)).toList();
    }
    @Override public org.bukkit.Raid locateNearestRaid(org.bukkit.Location location, int radius) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (radius < 0) throw new IllegalArgumentException("radius < 0");
        var raid = getHandle().getRaids().getNearbyRaid(new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()), radius * radius);
        return raid == null ? null : new CraftRaid(raid);
    }
    private CraftChunk chunk(int x, int z) {
        long key = net.minecraft.world.level.ChunkPos.asLong(x, z);
        return chunks.get(key, () -> new CraftChunk(this, x, z));
    }
    @Override public org.bukkit.Chunk getChunkAt(int x, int z) { return getChunkAt(x, z, true); }
    @Override public org.bukkit.Chunk getChunkAt(int x, int z, boolean generate) {
        var nativeChunk = getHandle().getChunkSource().getChunk(x, z, net.minecraft.world.level.chunk.ChunkStatus.FULL, generate);
        return nativeChunk instanceof net.minecraft.world.level.chunk.LevelChunk ? chunk(x, z) : null;
    }
    @Override public org.bukkit.Chunk getChunkAt(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return getChunkAt(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }
    @Override public org.bukkit.Chunk getChunkAt(org.bukkit.block.Block block) {
        java.util.Objects.requireNonNull(block, "block");
        if (block.getWorld() != this) throw new IllegalArgumentException("Block is in a different world");
        return getChunkAt(block.getX() >> 4, block.getZ() >> 4);
    }
    @Override public java.util.concurrent.CompletableFuture<org.bukkit.Chunk> getChunkAtAsync(int x, int z, boolean generate, boolean urgent) {
        var manager = getHandle().getChunkSource();
        return manager.getChunkFuture(x, z, net.minecraft.world.level.chunk.ChunkStatus.FULL, generate)
                .thenApply(result -> result.map(loaded -> chunk(x, z), unloaded -> null));
    }
    private it.unimi.dsi.fastutil.objects.ObjectCollection<net.minecraft.server.level.ChunkHolder> visibleHolders() {
        var world = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        var storage = (dev.meldrite.v1201.hook.ThreadedAnvilChunkStoragePaperAccessMixin) world.getChunkSource().chunkMap;
        return storage.meldrite$getChunkHolders().values();
    }
    @Override public int getChunkCount() {
        int count = 0;
        for (var holder : visibleHolders()) if (holder.getFullChunk() != null) count++;
        return count;
    }
    @Override public org.bukkit.Chunk[] getLoadedChunks() {
        var chunks = new java.util.ArrayList<org.bukkit.Chunk>();
        for (var holder : visibleHolders()) {
            var loaded = holder.getFullChunk();
            if (loaded != null) chunks.add(chunk(loaded.getPos().x, loaded.getPos().z));
        }
        return chunks.toArray(org.bukkit.Chunk[]::new);
    }
    @Override public int getTileEntityCount() {
        int count = 0;
        for (var holder : visibleHolders()) {
            var loaded = holder.getFullChunk();
            if (loaded != null) count += loaded.getBlockEntities().size();
        }
        return count;
    }
    @Override public org.bukkit.ChunkSnapshot getEmptyChunkSnapshot(int x, int z, boolean includeBiome, boolean includeBiomeTempRain) {
        getHandle();
        return CraftChunkSnapshot.empty(this, x, z, includeBiome, includeBiomeTempRain);
    }
    @Override public boolean isChunkGenerated(int x, int z) {
        return getHandle().getChunkSource().getChunk(x, z, net.minecraft.world.level.chunk.ChunkStatus.FULL, false) instanceof net.minecraft.world.level.chunk.LevelChunk;
    }
    @Override public boolean isChunkInUse(int x, int z) { return getHandle().areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x, z)); }
    @Override public boolean isChunkLoaded(int x, int z) { return getHandle().getChunkSource().hasChunk(x, z); }
    @Override public boolean isChunkLoaded(org.bukkit.Chunk chunk) {
        return chunk != null && chunk.getWorld() == this && isChunkLoaded(chunk.getX(), chunk.getZ());
    }
    @Override public boolean refreshChunk(int x, int z) {
        requireWritable();
        var manager = getHandle().getChunkSource();
        var chunk = manager.getChunkNow(x, z);
        if (chunk == null) return false;
        var packet = new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(chunk, manager.getLightEngine(), null, null);
        for (var player : manager.chunkMap.getPlayersCloseForSpawning(chunk.getPos())) {
            if (player.connection != null) player.connection.send(packet);
        }
        return true;
    }
    @Override public void loadChunk(int x, int z) { loadChunk(x, z, true); }
    @Override public boolean loadChunk(int x, int z, boolean generate) {
        requireWritable();
        var nativeChunk = getHandle().getChunkSource().getChunk(x, z, net.minecraft.world.level.chunk.ChunkStatus.FULL, generate);
        if (!(nativeChunk instanceof net.minecraft.world.level.chunk.LevelChunk)) return false;
        dev.meldrite.v1201.compat.NativeChunkTickets.addLoad(getHandle(), x, z);
        return true;
    }
    @Override public void loadChunk(org.bukkit.Chunk chunk) {
        if (chunk == null || chunk.getWorld() != this) throw new IllegalArgumentException("Chunk is in a different world");
        loadChunk(chunk.getX(), chunk.getZ());
    }
    @Override public boolean unloadChunk(int x, int z) { return unloadChunk(x, z, true); }
    @Override public boolean unloadChunk(int x, int z, boolean save) {
        requireWritable();
        var nativeWorld = getHandle();
        long key = net.minecraft.world.level.ChunkPos.asLong(x, z);
        if (nativeWorld.getForcedChunks().contains(key)
                || nativeWorld.players().stream().anyMatch(player -> player.chunkPosition().x == x && player.chunkPosition().z == z)) return false;
        return dev.meldrite.v1201.compat.NativeChunkTickets.removeLoad(nativeWorld, x, z);
    }
    @Override public boolean unloadChunk(org.bukkit.Chunk chunk) {
        return chunk != null && chunk.getWorld() == this && unloadChunk(chunk.getX(), chunk.getZ());
    }
    @Override public boolean unloadChunkRequest(int x, int z) { return unloadChunk(x, z); }
    @Override public boolean isChunkForceLoaded(int x, int z) { return getHandle().getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(x, z)); }
    @Override public void setChunkForceLoaded(int x, int z, boolean forced) { requireWritable(); getHandle().setChunkForced(x, z, forced); }
    @Override public java.util.Collection<org.bukkit.Chunk> getForceLoadedChunks() {
        return getHandle().getForcedChunks().longStream().mapToObj(key -> (org.bukkit.Chunk) chunk(
                net.minecraft.world.level.ChunkPos.getX(key), net.minecraft.world.level.ChunkPos.getZ(key))).toList();
    }
    @Override public boolean addPluginChunkTicket(int x, int z, org.bukkit.plugin.Plugin plugin) { requireWritable(); return dev.meldrite.v1201.compat.NativeChunkTickets.addPlugin(getHandle(), x, z, plugin); }
    @Override public boolean removePluginChunkTicket(int x, int z, org.bukkit.plugin.Plugin plugin) { requireWritable(); return dev.meldrite.v1201.compat.NativeChunkTickets.removePlugin(getHandle(), x, z, plugin); }
    @Override public void removePluginChunkTickets(org.bukkit.plugin.Plugin plugin) {
        requireWritable();
        dev.meldrite.v1201.compat.NativeChunkTickets.removePlugins(getHandle(), plugin);
    }
    @Override public java.util.Collection<org.bukkit.plugin.Plugin> getPluginChunkTickets(int x, int z) { return dev.meldrite.v1201.compat.NativeChunkTickets.plugins(getHandle(), x, z); }
    @Override public java.util.Map<org.bukkit.plugin.Plugin, java.util.Collection<org.bukkit.Chunk>> getPluginChunkTickets() {
        return dev.meldrite.v1201.compat.NativeChunkTickets.allPlugins(getHandle(), this::chunk);
    }
    @Override public org.bukkit.block.Block getBlockAt(int x, int y, int z) {
        getHandle();
        return context.block(new dev.meldrite.foundation.BlockPosition(delegate.reference().key(), x, y, z));
    }
    @Override public org.bukkit.block.Block getBlockAt(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location).checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return getBlockAt(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }
    @Override public org.bukkit.block.BlockState getBlockState(int x, int y, int z) { return getBlockAt(x, y, z).getState(); }
    @Override public org.bukkit.block.BlockState getBlockState(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return getBlockState(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }
    @Override public boolean generateTree(org.bukkit.Location location, org.bukkit.TreeType type) {
        requireWritable();
        return generateTree(location, new org.bukkit.craftbukkit.v1_20_R1.util.RandomSourceWrapper.RandomWrapper(getHandle().getRandom()), type);
    }
    @Override public boolean generateTree(org.bukkit.Location location, java.util.Random random, org.bukkit.TreeType type) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        java.util.Objects.requireNonNull(random, "random"); java.util.Objects.requireNonNull(type, "type");
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        requireWritable();
        var world = getHandle();
        return generateTree(world, location, random, type);
    }
    @Override public boolean generateTree(org.bukkit.Location location, java.util.Random random, org.bukkit.TreeType type,
            org.bukkit.util.Consumer<org.bukkit.block.BlockState> consumer) {
        return generateTree(location, random, type, (java.util.function.Predicate<org.bukkit.block.BlockState>) state -> {
            if (consumer != null) consumer.accept(state);
            return true;
        });
    }
    @Override public boolean generateTree(org.bukkit.Location location, java.util.Random random, org.bukkit.TreeType type,
            java.util.function.Predicate<org.bukkit.block.BlockState> predicate) {
        var captured = captureTree(location, random, type);
        for (var state : captured.blocks().getList()) if (predicate == null || predicate.test(state)) state.update(true);
        return captured.generated();
    }
    @Override public boolean generateTree(org.bukkit.Location location, org.bukkit.TreeType type, org.bukkit.BlockChangeDelegate changes) {
        if (changes == null) throw new IllegalArgumentException("Block change delegate cannot be null");
        requireWritable();
        var captured = captureTree(location,
                new org.bukkit.craftbukkit.v1_20_R1.util.RandomSourceWrapper.RandomWrapper(getHandle().getRandom()), type);
        if (captured.generated()) for (var entry : captured.blocks().getBlocks().entrySet()) {
            var pos = entry.getKey();
            changes.setBlockData(pos.getX(), pos.getY(), pos.getZ(), org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData.fromData(entry.getValue()));
        }
        return captured.generated();
    }
    private record CapturedTree(org.bukkit.craftbukkit.v1_20_R1.util.BlockStateListPopulator blocks, boolean generated) {}
    private CapturedTree captureTree(org.bukkit.Location location, java.util.Random random, org.bukkit.TreeType type) {
        validateSpawnLocation(location);
        if (random == null || type == null) throw new IllegalArgumentException("Random and tree type cannot be null");
        requireWritable();
        var blocks = new org.bukkit.craftbukkit.v1_20_R1.util.BlockStateListPopulator(getHandle());
        return new CapturedTree(blocks, generateTree(blocks, location, random, type));
    }
    public boolean generateTree(net.minecraft.world.level.WorldGenLevel access, org.bukkit.Location location,
            java.util.Random random, org.bukkit.TreeType type) {
        var origin = new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        var source = new org.bukkit.craftbukkit.v1_20_R1.util.RandomSourceWrapper(random);
        if (type == org.bukkit.TreeType.CHORUS_PLANT) {
            net.minecraft.world.level.block.ChorusFlowerBlock.generatePlant(access, origin, source, 8);
            return true;
        }
        var key = switch (type) {
            case TREE -> net.minecraft.data.worldgen.features.TreeFeatures.OAK;
            case BIG_TREE -> net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK;
            case REDWOOD -> net.minecraft.data.worldgen.features.TreeFeatures.SPRUCE;
            case TALL_REDWOOD -> net.minecraft.data.worldgen.features.TreeFeatures.PINE;
            case BIRCH -> net.minecraft.data.worldgen.features.TreeFeatures.BIRCH;
            case JUNGLE -> net.minecraft.data.worldgen.features.TreeFeatures.MEGA_JUNGLE_TREE;
            case SMALL_JUNGLE -> net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE_NO_VINE;
            case COCOA_TREE -> net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE;
            case JUNGLE_BUSH -> net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_BUSH;
            case RED_MUSHROOM -> net.minecraft.data.worldgen.features.TreeFeatures.HUGE_RED_MUSHROOM;
            case BROWN_MUSHROOM -> net.minecraft.data.worldgen.features.TreeFeatures.HUGE_BROWN_MUSHROOM;
            case SWAMP -> net.minecraft.data.worldgen.features.TreeFeatures.SWAMP_OAK;
            case ACACIA -> net.minecraft.data.worldgen.features.TreeFeatures.ACACIA;
            case DARK_OAK -> net.minecraft.data.worldgen.features.TreeFeatures.DARK_OAK;
            case MEGA_REDWOOD -> net.minecraft.data.worldgen.features.TreeFeatures.MEGA_SPRUCE;
            case TALL_BIRCH -> net.minecraft.data.worldgen.features.TreeFeatures.SUPER_BIRCH_BEES_0002;
            case CRIMSON_FUNGUS -> net.minecraft.data.worldgen.features.TreeFeatures.CRIMSON_FUNGUS_PLANTED;
            case WARPED_FUNGUS -> net.minecraft.data.worldgen.features.TreeFeatures.WARPED_FUNGUS_PLANTED;
            case AZALEA -> net.minecraft.data.worldgen.features.TreeFeatures.AZALEA_TREE;
            case MANGROVE -> net.minecraft.data.worldgen.features.TreeFeatures.MANGROVE;
            case TALL_MANGROVE -> net.minecraft.data.worldgen.features.TreeFeatures.TALL_MANGROVE;
            case CHERRY -> net.minecraft.data.worldgen.features.TreeFeatures.CHERRY;
            case CHORUS_PLANT -> throw new AssertionError("Handled above");
        };
        var feature = access.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE).get(key);
        if (feature == null) throw new IllegalStateException("Configured tree feature is missing: " + key.location());
        return feature.place(access, getHandle().getChunkSource().getGenerator(), source, origin);
    }
    @Override public void setBiome(org.bukkit.Location location, org.bukkit.block.Biome biome) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        setBiome(location.getBlockX(), location.getBlockY(), location.getBlockZ(), biome);
    }

    private void validateSpawnLocation(org.bukkit.Location location) {
        if (location == null) throw new IllegalArgumentException("Location cannot be null");
        location.checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
    }
    @Override public org.bukkit.entity.Entity spawnEntity(org.bukkit.Location location, org.bukkit.entity.EntityType type) {
        return spawnEntity(location, type, true);
    }
    @Override public org.bukkit.entity.Entity spawnEntity(org.bukkit.Location location, org.bukkit.entity.EntityType type, boolean randomizeData) {
        dev.meldrite.v1201.compat.NativeEntitySpawner.validateType(type);
        return spawnNative(location, type, null, randomizeData, null, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM);
    }
    @Override public <T extends org.bukkit.entity.Entity> T spawn(org.bukkit.Location location, Class<T> type) {
        return spawn(location, type, true, null);
    }
    @Override public <T extends org.bukkit.entity.Entity> T spawn(org.bukkit.Location location, Class<T> type,
            boolean randomizeData, org.bukkit.util.Consumer<T> consumer) {
        return spawnNative(location, dev.meldrite.v1201.compat.NativeEntitySpawner.type(type), type, randomizeData,
                consumer, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM);
    }
    @Override public <T extends org.bukkit.entity.Entity> T spawn(org.bukkit.Location location, Class<T> type,
            org.bukkit.util.Consumer<T> consumer, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        return spawnNative(location, dev.meldrite.v1201.compat.NativeEntitySpawner.type(type), type, true, consumer, reason);
    }
    private <T extends org.bukkit.entity.Entity> T spawnNative(org.bukkit.Location location, org.bukkit.entity.EntityType type,
            Class<T> apiType, boolean randomizeData, org.bukkit.util.Consumer<T> consumer,
            org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        validateSpawnLocation(location);
        if (reason == null) throw new IllegalArgumentException("Spawn reason cannot be null");
        requireWritable();
        var world = getHandle();
        var entity = dev.meldrite.v1201.compat.NativeEntitySpawner.create(world, location, type, apiType, randomizeData);
        @SuppressWarnings("unchecked") T result = apiType == null ? (T) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity)
                : apiType.cast(dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity));
        return dev.meldrite.v1201.compat.NativeEntitySpawner.add(world, entity, result, reason, randomizeData, consumer,
                context.server().getPluginManager());
    }
    @Override public org.bukkit.entity.Arrow spawnArrow(org.bukkit.Location location, org.bukkit.util.Vector direction, float speed, float spread) {
        return spawnArrow(location, direction, speed, spread, org.bukkit.entity.Arrow.class);
    }
    @Override public <T extends org.bukkit.entity.AbstractArrow> T spawnArrow(org.bukkit.Location location,
            org.bukkit.util.Vector direction, float speed, float spread, Class<T> type) {
        validateSpawnLocation(location);
        if (direction == null || type == null) throw new IllegalArgumentException("Direction and arrow class cannot be null");
        direction.checkFinite();
        if (!Float.isFinite(speed) || !Float.isFinite(spread)) throw new IllegalArgumentException("Arrow speed and spread must be finite");
        var entityType = dev.meldrite.v1201.compat.NativeEntitySpawner.type(type);
        if (entityType != org.bukkit.entity.EntityType.ARROW && entityType != org.bukkit.entity.EntityType.SPECTRAL_ARROW
                && entityType != org.bukkit.entity.EntityType.TRIDENT) throw new IllegalArgumentException("Class is not an arrow: " + type.getName());
        requireWritable();
        var world = getHandle();
        var entity = (net.minecraft.world.entity.projectile.AbstractArrow) dev.meldrite.v1201.compat.NativeEntitySpawner.create(world, location, entityType, type, true);
        entity.shoot(direction.getX(), direction.getY(), direction.getZ(), speed, spread);
        entity.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED;
        var result = type.cast(dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity));
        return dev.meldrite.v1201.compat.NativeEntitySpawner.add(world, entity, result,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM, false, null, context.server().getPluginManager());
    }
    @Override public org.bukkit.entity.FallingBlock spawnFallingBlock(org.bukkit.Location location, org.bukkit.block.data.BlockData data) {
        validateSpawnLocation(location);
        if (!(data instanceof org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData nativeData)
                || data.getMaterial().isAir()) throw new IllegalArgumentException("Falling block data must be a non-air native block");
        requireWritable();
        var world = getHandle();
        var entity = dev.meldrite.v1201.compat.NativeEntitySpawner.fallingBlock(world, location, nativeData.getState());
        var result = (org.bukkit.entity.FallingBlock) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity);
        return dev.meldrite.v1201.compat.NativeEntitySpawner.add(world, entity, result,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM, false, null, context.server().getPluginManager());
    }
    @Override public org.bukkit.entity.FallingBlock spawnFallingBlock(org.bukkit.Location location, org.bukkit.material.MaterialData data) {
        if (data == null) throw new IllegalArgumentException("Falling block data cannot be null");
        return spawnFallingBlock(location, data.getItemType(), data.getData());
    }
    @Override public org.bukkit.entity.FallingBlock spawnFallingBlock(org.bukkit.Location location, org.bukkit.Material material, byte data) {
        if (material == null || !material.isBlock() || material.isAir()) throw new IllegalArgumentException("Material must be a non-air block");
        return spawnFallingBlock(location, org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData.fromData(
                org.bukkit.craftbukkit.legacy.CraftLegacy.fromLegacyData(material, data)));
    }

    @Override public org.bukkit.entity.Item dropItem(org.bukkit.Location location, org.bukkit.inventory.ItemStack item) {
        return dropItem(location, item, null);
    }
    @Override public org.bukkit.entity.Item dropItem(org.bukkit.Location location, org.bukkit.inventory.ItemStack item,
            org.bukkit.util.Consumer<org.bukkit.entity.Item> consumer) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        java.util.Objects.requireNonNull(item, "item");
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        if (item.getType().isAir() || item.getAmount() <= 0) throw new IllegalArgumentException("Cannot drop an empty item stack");
        requireWritable();
        var world = getHandle();
        var nativeItem = new net.minecraft.world.entity.item.ItemEntity(world, location.getX(), location.getY(), location.getZ(),
                org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(item));
        nativeItem.setPickUpDelay(10);
        var result = (org.bukkit.entity.Item) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(nativeItem);
        return dev.meldrite.v1201.compat.NativeEntitySpawner.add(world, nativeItem, result,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM, false, consumer, context.server().getPluginManager());
    }
    @Override public org.bukkit.entity.Item dropItemNaturally(org.bukkit.Location location, org.bukkit.inventory.ItemStack item) {
        return dropItemNaturally(location, item, null);
    }
    @Override public org.bukkit.entity.Item dropItemNaturally(org.bukkit.Location location, org.bukkit.inventory.ItemStack item,
            org.bukkit.util.Consumer<org.bukkit.entity.Item> consumer) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        var random = getHandle().getRandom();
        var natural = location.clone().add(random.nextDouble() * 0.5 - 0.25, random.nextDouble() * 0.5 - 0.25, random.nextDouble() * 0.5 - 0.25);
        return dropItem(natural, item, consumer);
    }

    private org.bukkit.entity.LightningStrike strikeLightning(org.bukkit.Location location, boolean cosmetic) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        requireWritable();
        var world = getHandle();
        var lightning = new net.minecraft.world.entity.LightningBolt(net.minecraft.world.entity.EntityType.LIGHTNING_BOLT, world);
        lightning.moveTo(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        lightning.setVisualOnly(cosmetic);
        var result = (org.bukkit.entity.LightningStrike) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(lightning);
        return dev.meldrite.v1201.compat.NativeEntitySpawner.add(world, lightning, result,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM, false, null, context.server().getPluginManager());
    }
    @Override public org.bukkit.entity.LightningStrike strikeLightning(org.bukkit.Location location) { return strikeLightning(location, false); }
    @Override public org.bukkit.entity.LightningStrike strikeLightningEffect(org.bukkit.Location location) { return strikeLightning(location, true); }

    private boolean explode(double x, double y, double z, float power, boolean setFire, boolean breakBlocks, org.bukkit.entity.Entity source) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(power) || power < 0) {
            throw new IllegalArgumentException("Explosion coordinates and power must be finite and nonnegative");
        }
        requireWritable();
        net.minecraft.world.entity.Entity nativeSource = null;
        if (source != null) {
            if (!(source instanceof org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity craft) || craft.getWorld() != this) {
                throw new IllegalArgumentException("Explosion source is not in this world");
            }
            nativeSource = craft.getHandle();
        }
        var sourceType = !breakBlocks ? net.minecraft.world.level.Level.ExplosionInteraction.NONE
                : nativeSource == null ? net.minecraft.world.level.Level.ExplosionInteraction.BLOCK
                : net.minecraft.world.level.Level.ExplosionInteraction.MOB;
        var explosion = getHandle().explode(nativeSource, null, new net.minecraft.world.level.ExplosionDamageCalculator(),
                x, y, z, power, setFire, sourceType);
        return explosion != null && !((dev.meldrite.v1201.compat.ExplosionEventAccess) explosion).meldrite$wasCancelled();
    }
    @Override public boolean createExplosion(double x, double y, double z, float power) { return explode(x, y, z, power, false, true, null); }
    @Override public boolean createExplosion(double x, double y, double z, float power, boolean setFire) { return explode(x, y, z, power, setFire, true, null); }
    @Override public boolean createExplosion(double x, double y, double z, float power, boolean setFire, boolean breakBlocks) { return explode(x, y, z, power, setFire, breakBlocks, null); }
    @Override public boolean createExplosion(double x, double y, double z, float power, boolean setFire, boolean breakBlocks, org.bukkit.entity.Entity source) { return explode(x, y, z, power, setFire, breakBlocks, source); }
    @Override public boolean createExplosion(org.bukkit.Location location, float power) { return createExplosion(location, power, false, true); }
    @Override public boolean createExplosion(org.bukkit.Location location, float power, boolean setFire) { return createExplosion(location, power, setFire, true); }
    @Override public boolean createExplosion(org.bukkit.Location location, float power, boolean setFire, boolean breakBlocks) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return explode(location.getX(), location.getY(), location.getZ(), power, setFire, breakBlocks, null);
    }
    @Override public boolean createExplosion(org.bukkit.Location location, float power, boolean setFire, boolean breakBlocks, org.bukkit.entity.Entity source) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return explode(location.getX(), location.getY(), location.getZ(), power, setFire, breakBlocks, source);
    }
    @Override public boolean createExplosion(org.bukkit.entity.Entity source, org.bukkit.Location location, float power, boolean setFire, boolean breakBlocks) {
        return createExplosion(location, power, setFire, breakBlocks, source);
    }

    private static net.minecraft.sounds.SoundSource soundCategory(org.bukkit.SoundCategory category) {
        return net.minecraft.sounds.SoundSource.valueOf(java.util.Objects.requireNonNull(category, "category").name());
    }
    @Override public void playEffect(org.bukkit.Location location, org.bukkit.Effect effect, int data) { playEffect(location, effect, data, 64); }
    @Override public void playEffect(org.bukkit.Location location, org.bukkit.Effect effect, int data, int radius) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        java.util.Objects.requireNonNull(effect, "effect");
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        if (radius < 0) throw new IllegalArgumentException("radius must be nonnegative");
        var packet = new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(effect.getId(),
                new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()), data, false);
        double squaredRadius = (double) radius * radius;
        for (var player : getHandle().players()) {
            if (player.connection != null && player.distanceToSqr(location.getX(), location.getY(), location.getZ()) <= squaredRadius) {
                player.connection.send(packet);
            }
        }
    }
    @Override public <T> void playEffect(org.bukkit.Location location, org.bukkit.Effect effect, T data) { playEffect(location, effect, data, 64); }
    @Override public <T> void playEffect(org.bukkit.Location location, org.bukkit.Effect effect, T data, int radius) {
        java.util.Objects.requireNonNull(effect, "effect");
        if (data != null && (effect.getData() == null || !effect.getData().isInstance(data))) throw new IllegalArgumentException("Invalid effect data for " + effect);
        if (data == null && effect.getData() != null) throw new IllegalArgumentException("Effect requires data: " + effect);
        playEffect(location, effect, CraftEffect.getDataValue(effect, data), radius);
    }
    private void playSound(double x, double y, double z, org.bukkit.Sound sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        playSound(x, y, z, org.bukkit.craftbukkit.v1_20_R1.CraftSound.getSoundEffect(sound), category, volume, pitch);
    }
    private void playSound(double x, double y, double z, String sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        playSound(x, y, z, org.bukkit.craftbukkit.v1_20_R1.CraftSound.getSoundEffect(sound), category, volume, pitch);
    }
    private void playSound(double x, double y, double z, net.minecraft.sounds.SoundEvent sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        getHandle().playSeededSound(null, x, y, z, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), soundCategory(category), volume, pitch, getHandle().getRandom().nextLong());
    }
    @Override public void playSound(org.bukkit.Location location, org.bukkit.Sound sound, float volume, float pitch) { playSound(location, sound, org.bukkit.SoundCategory.MASTER, volume, pitch); }
    @Override public void playSound(org.bukkit.Location location, String sound, float volume, float pitch) { playSound(location, sound, org.bukkit.SoundCategory.MASTER, volume, pitch); }
    @Override public void playSound(org.bukkit.Location location, org.bukkit.Sound sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        java.util.Objects.requireNonNull(location, "location").checkFinite(); if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        playSound(location.getX(), location.getY(), location.getZ(), sound, category, volume, pitch);
    }
    @Override public void playSound(org.bukkit.Location location, String sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        java.util.Objects.requireNonNull(location, "location").checkFinite(); if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        playSound(location.getX(), location.getY(), location.getZ(), sound, category, volume, pitch);
    }
    private void playSound(org.bukkit.entity.Entity entity, net.minecraft.sounds.SoundEvent sound, org.bukkit.SoundCategory category, float volume, float pitch) {
        if (!(entity instanceof org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity craft) || craft.getWorld() != this) throw new IllegalArgumentException("Sound source is not in this world");
        getHandle().playSeededSound(null, craft.getHandle(), net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), soundCategory(category), volume, pitch, getHandle().getRandom().nextLong());
    }
    @Override public void playSound(org.bukkit.entity.Entity entity, org.bukkit.Sound sound, float volume, float pitch) { playSound(entity, sound, org.bukkit.SoundCategory.MASTER, volume, pitch); }
    @Override public void playSound(org.bukkit.entity.Entity entity, String sound, float volume, float pitch) { playSound(entity, sound, org.bukkit.SoundCategory.MASTER, volume, pitch); }
    @Override public void playSound(org.bukkit.entity.Entity entity, org.bukkit.Sound sound, org.bukkit.SoundCategory category, float volume, float pitch) { playSound(entity, org.bukkit.craftbukkit.v1_20_R1.CraftSound.getSoundEffect(sound), category, volume, pitch); }
    @Override public void playSound(org.bukkit.entity.Entity entity, String sound, org.bukkit.SoundCategory category, float volume, float pitch) { playSound(entity, org.bukkit.craftbukkit.v1_20_R1.CraftSound.getSoundEffect(sound), category, volume, pitch); }

    private <T> void spawnParticleNative(org.bukkit.Particle particle, double x, double y, double z, int count,
            double offsetX, double offsetY, double offsetZ, double extra, T data) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || count < 0) throw new IllegalArgumentException("Invalid particle parameters");
        getHandle().sendParticles(org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toNMS(particle, data), x, y, z, count, offsetX, offsetY, offsetZ, extra);
    }
    @Override public void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count) { spawnParticle(particle, x, y, z, count, 0, 0, 0, 0, null); }
    @Override public void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ) { spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, 0, null); }
    @Override public void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, double extra) { spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, extra, null); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, double extra, T data) { spawnParticleNative(particle, x, y, z, count, offsetX, offsetY, offsetZ, extra, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, T data) { spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, 0, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count, T data) { spawnParticle(particle, x, y, z, count, 0, 0, 0, 0, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, double extra, T data, boolean force) { spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, extra, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, java.util.List<org.bukkit.entity.Player> receivers, org.bukkit.entity.Player sender,
            double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, double extra, T data, boolean force) {
        java.util.Objects.requireNonNull(receivers, "receivers");
        var effect = org.bukkit.craftbukkit.v1_20_R1.CraftParticle.toNMS(particle, data);
        for (var receiver : receivers) {
            if (!(receiver instanceof org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer player) || player.getWorld() != this) continue;
            getHandle().sendParticles(player.getHandle(), effect, force, x, y, z, count, offsetX, offsetY, offsetZ, extra);
        }
    }
    @Override public void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count) { spawnParticle(particle, location, count, 0, 0, 0, 0, null); }
    @Override public void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count, double offsetX, double offsetY, double offsetZ) { spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, 0, null); }
    @Override public void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count, double offsetX, double offsetY, double offsetZ, double extra) { spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra, null); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count, double offsetX, double offsetY, double offsetZ, double extra, T data) { java.util.Objects.requireNonNull(location, "location").checkFinite(); if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world"); spawnParticle(particle, location.getX(), location.getY(), location.getZ(), count, offsetX, offsetY, offsetZ, extra, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count, double offsetX, double offsetY, double offsetZ, double extra, T data, boolean force) { spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count, double offsetX, double offsetY, double offsetZ, T data) { spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, 0, data); }
    @Override public <T> void spawnParticle(org.bukkit.Particle particle, org.bukkit.Location location, int count, T data) { spawnParticle(particle, location, count, 0, 0, 0, 0, data); }

    @Override public org.bukkit.generator.BiomeProvider getBiomeProvider() {
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(getHandle());
        return owned == null ? null : owned.biomeProvider();
    }
    @Override public org.bukkit.generator.BiomeProvider vanillaBiomeProvider() {
        var world = getHandle();
        var generator = world.getChunkSource().getGenerator();
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(world);
        if (owned != null) return dev.meldrite.v1201.compat.NativeWorldGeneration.vanilla(
                owned.nativeGenerator().getBiomeSource(), world.getChunkSource().randomState().sampler());
        return dev.meldrite.v1201.compat.NativeWorldGeneration.vanilla(generator.getBiomeSource(),
                world.getChunkSource().randomState().sampler());
    }

    private net.minecraft.core.BlockPos queryPosition(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(getHandle());
        return new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    @Override public org.bukkit.Location findLightningRod(org.bukkit.Location location) {
        var position = queryPosition(location);
        return ((dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin) getHandle()).meldrite$findLightningRod(position)
                .map(rod -> new org.bukkit.Location(this, rod.getX(), rod.getY() - 1, rod.getZ())).orElse(null);
    }

    @Override public org.bukkit.Location findLightningTarget(org.bukkit.Location location) {
        var position = queryPosition(location);
        var world = getHandle();
        var surface = world.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, position);
        var rod = ((dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin) world).meldrite$findLightningRod(surface);
        if (rod.isPresent()) {
            var target = rod.get();
            return new org.bukkit.Location(this, target.getX(), target.getY(), target.getZ());
        }
        var area = new net.minecraft.world.phys.AABB(surface,
                new net.minecraft.core.BlockPos(surface.getX(), world.getMaxBuildHeight(), surface.getZ())).inflate(3);
        var entities = world.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area,
                entity -> entity.isAlive() && world.canSeeSky(entity.blockPosition()));
        if (entities.isEmpty()) return null;
        var target = entities.get(world.getRandom().nextInt(entities.size())).blockPosition();
        return new org.bukkit.Location(this, target.getX(), target.getY(), target.getZ());
    }

    @Override public org.bukkit.Location locateNearestBiome(org.bukkit.Location origin, org.bukkit.block.Biome biome, int radius) {
        return locateNearestBiome(origin, biome, radius, 8);
    }

    @Override public org.bukkit.Location locateNearestBiome(org.bukkit.Location origin, org.bukkit.block.Biome biome, int radius, int step) {
        var position = queryPosition(origin);
        java.util.Objects.requireNonNull(biome, "biome");
        if (radius < 0) throw new IllegalArgumentException("radius < 0");
        if (step <= 0) throw new IllegalArgumentException("step <= 0");
        var world = getHandle();
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                new net.minecraft.resources.ResourceLocation(biome.getKey().getNamespace(), biome.getKey().getKey()));
        if (world.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolder(key).isEmpty()) {
            throw new IllegalArgumentException("Unknown native biome: " + biome.getKey());
        }
        var found = world.findClosestBiome3d(holder -> holder.is(key), position, radius, step, step);
        if (found == null) return null;
        var target = found.getFirst();
        return new org.bukkit.Location(this, target.getX(), target.getY(), target.getZ());
    }

    @Override public org.bukkit.Location locateNearestStructure(org.bukkit.Location origin, org.bukkit.StructureType type,
            int radius, boolean findUnexplored) {
        java.util.Objects.requireNonNull(type, "type");
        var registry = getHandle().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        String name = type.getName().equals("mansion") ? "woodland_mansion" : type.getName();
        var id = new net.minecraft.resources.ResourceLocation("minecraft", name);
        var tag = registry.getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, id));
        net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures;
        if (tag.isPresent()) structures = tag.get();
        else {
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, id);
            var holder = registry.getHolder(key).orElseThrow(() -> new IllegalArgumentException("Unknown native structure: " + id));
            structures = net.minecraft.core.HolderSet.direct(holder);
        }
        var result = locateStructure(origin, structures, radius, findUnexplored);
        return result == null ? null : result.getLocation();
    }

    @Override public org.bukkit.util.StructureSearchResult locateNearestStructure(org.bukkit.Location origin,
            org.bukkit.generator.structure.Structure structure, int radius, boolean findUnexplored) {
        java.util.Objects.requireNonNull(structure, "structure");
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                new net.minecraft.resources.ResourceLocation(structure.getKey().getNamespace(), structure.getKey().getKey()));
        var holder = getHandle().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .getHolder(key).orElseThrow(() -> new IllegalArgumentException("Unknown native structure: " + structure.getKey()));
        return locateStructure(origin, net.minecraft.core.HolderSet.direct(holder), radius, findUnexplored);
    }

    @Override public org.bukkit.util.StructureSearchResult locateNearestStructure(org.bukkit.Location origin,
            org.bukkit.generator.structure.StructureType type, int radius, boolean findUnexplored) {
        java.util.Objects.requireNonNull(type, "type");
        var id = new net.minecraft.resources.ResourceLocation(type.getKey().getNamespace(), type.getKey().getKey());
        var nativeType = net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_TYPE.getOptional(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown native structure type: " + type.getKey()));
        var structures = getHandle().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .holders().filter(holder -> holder.value().type() == nativeType).map(holder ->
                        (net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>) holder).toList();
        return locateStructure(origin, net.minecraft.core.HolderSet.direct(structures), radius, findUnexplored);
    }

    private org.bukkit.util.StructureSearchResult locateStructure(org.bukkit.Location origin,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
            int radius, boolean findUnexplored) {
        var position = queryPosition(origin);
        if (radius < 0) throw new IllegalArgumentException("radius < 0");
        var world = getHandle();
        var found = world.getChunkSource().getGenerator().findNearestMapStructure(world, structures, position, radius, findUnexplored);
        return dev.meldrite.v1201.compat.NativeStructureLocateEvents.bukkitResult(this, found);
    }

    // World queries use each Loader's live dimension, biome and heightmap state.
    private org.bukkit.block.Biome biome(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> entry) {
        return dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(entry);
    }

    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> nativeBiome(int x, int y, int z) {
        return getHandle().getBiomeManager().getBiome(new net.minecraft.core.BlockPos(x, y, z));
    }

    @Override public org.bukkit.block.Biome getBiome(int x, int z) { return biome(nativeBiome(x, 0, z)); }
    @Override public org.bukkit.block.Biome getBiome(int x, int y, int z) { return biome(nativeBiome(x, y, z)); }
    @Override public org.bukkit.block.Biome getComputedBiome(int x, int y, int z) { return getBiome(x, y, z); }
    @Override public org.bukkit.block.Biome getBiome(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return getBiome(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }
    @Override public double getTemperature(int x, int z) { return getTemperature(x, 0, z); }
    @Override public double getTemperature(int x, int y, int z) {
        return nativeBiome(x, y, z).value().getBaseTemperature();
    }
    @Override public double getHumidity(int x, int z) { return getHumidity(x, 0, z); }
    @Override public double getHumidity(int x, int y, int z) {
        return dev.meldrite.v1201.compat.NativeBiomeValues.downfall(nativeBiome(x, y, z).value());
    }
    @Override public void setBiome(int x, int z, org.bukkit.block.Biome biome) {
        java.util.Objects.requireNonNull(biome, "biome");
        for (int y = getMinHeight(); y < getMaxHeight(); y++) setBiome(x, y, z, biome);
    }
    @Override public void setBiome(int x, int y, int z, org.bukkit.block.Biome biome) {
        java.util.Objects.requireNonNull(biome, "biome");
        var id = new net.minecraft.resources.ResourceLocation(biome.getKey().getNamespace(), biome.getKey().getKey());
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id);
        var entry = getHandle().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolder(key).orElse(null);
        if (entry == null) throw new IllegalArgumentException("Unknown native biome: " + biome.getKey());
        requireWritable();
        var chunk = getHandle().getChunkSource().getChunk(x >> 4, z >> 4, net.minecraft.world.level.chunk.ChunkStatus.FULL, true);
        if (!(chunk instanceof net.minecraft.world.level.chunk.LevelChunk worldChunk)) return;
        int section = getHandle().getSectionIndex(y);
        if (section < 0 || section >= worldChunk.getSections().length) return;
        var container = worldChunk.getSection(section).getBiomes();
        if (!(container instanceof net.minecraft.world.level.chunk.PalettedContainer<?>)) return;
        @SuppressWarnings("rawtypes") var paletted = (net.minecraft.world.level.chunk.PalettedContainer) container;
        paletted.set((x >> 2) & 3, (y >> 2) & 3, (z >> 2) & 3, entry);
        worldChunk.setUnsaved(true);
    }

    private int height(net.minecraft.world.level.levelgen.Heightmap.Types type, int x, int z) {
        var chunk = getHandle().getChunkSource().getChunk(x >> 4, z >> 4, net.minecraft.world.level.chunk.ChunkStatus.FULL, true);
        return chunk.getHeight(type, x & 15, z & 15);
    }
    @Override public int getHighestBlockYAt(int x, int z) { return getHighestBlockYAt(x, z, org.bukkit.HeightMap.MOTION_BLOCKING); }
    @Override public int getHighestBlockYAt(int x, int z, org.bukkit.HeightMap heightMap) {
        return height(CraftHeightMap.toNMS(java.util.Objects.requireNonNull(heightMap, "heightMap")), x, z);
    }
    @Override public int getHighestBlockYAt(int x, int z, com.destroystokyo.paper.HeightmapType heightMap) {
        java.util.Objects.requireNonNull(heightMap, "heightMap");
        return switch (heightMap) {
            case LIGHT_BLOCKING -> height(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            case ANY -> height(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
            case SOLID -> height(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x, z);
            case SOLID_OR_LIQUID -> height(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            case SOLID_OR_LIQUID_NO_LEAVES -> height(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        };
    }
    @Override public org.bukkit.block.Block getHighestBlockAt(int x, int z) { return getBlockAt(x, getHighestBlockYAt(x, z), z); }
    @Override public org.bukkit.block.Block getHighestBlockAt(int x, int z, org.bukkit.HeightMap heightMap) { return getBlockAt(x, getHighestBlockYAt(x, z, heightMap), z); }
    @Override public org.bukkit.block.Block getHighestBlockAt(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        return getHighestBlockAt(location.getBlockX(), location.getBlockZ());
    }
    @Override public org.bukkit.block.Block getHighestBlockAt(org.bukkit.Location location, org.bukkit.HeightMap heightMap) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        return getHighestBlockAt(location.getBlockX(), location.getBlockZ(), heightMap);
    }

    @Override public int getMinHeight() { return getHandle().getMinBuildHeight(); }
    @Override public int getMaxHeight() { return getHandle().getMaxBuildHeight(); }
    @Override public int getLogicalHeight() { return getHandle().getLogicalHeight(); }
    @Override public boolean isNatural() { return getHandle().dimensionType().natural(); }
    @Override public boolean isBedWorks() { return getHandle().dimensionType().bedWorks(); }
    @Override public boolean hasSkyLight() { return getHandle().dimensionType().hasSkyLight(); }
    @Override public boolean hasSkylight() { return getHandle().dimensionType().hasSkyLight(); }
    @Override public boolean hasCeiling() { return getHandle().dimensionType().hasCeiling(); }
    @Override public boolean hasBedrockCeiling() { return getHandle().dimensionType().hasCeiling(); }
    @Override public boolean isPiglinSafe() { return getHandle().dimensionType().piglinSafe(); }
    @Override public boolean isRespawnAnchorWorks() { return getHandle().dimensionType().respawnAnchorWorks(); }
    @Override public boolean doesBedWork() { return getHandle().dimensionType().bedWorks(); }
    @Override public boolean doesRespawnAnchorWork() { return getHandle().dimensionType().respawnAnchorWorks(); }
    @Override public boolean isUltrawarm() { return getHandle().dimensionType().ultraWarm(); }
    @Override public boolean isUltraWarm() { return isUltrawarm(); }
    @Override public double getCoordinateScale() { return getHandle().dimensionType().coordinateScale(); }
    @Override public boolean isFixedTime() { return getHandle().dimensionType().hasFixedTime(); }
    @Override public boolean canGenerateStructures() {
        var world = getHandle();
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(world);
        return (owned == null ? world.getServer().getWorldData() : owned.data()).worldGenOptions().generateStructures();
    }
    @Override public org.bukkit.WorldType getWorldType() {
        var world = getHandle();
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(world);
        return owned == null ? (world.isFlat() ? org.bukkit.WorldType.FLAT : org.bukkit.WorldType.NORMAL) : owned.type();
    }
    @Override public boolean isAutoSave() { return !getHandle().noSave; }
    @Override public void setAutoSave(boolean value) { requireWritable(); getHandle().noSave = !value; }
    @Override public void save() {
        requireWritable();
        var world = getHandle();
        boolean disabled = world.noSave;
        world.noSave = false;
        try { world.save(null, true, false); }
        finally { world.noSave = disabled; }
    }
    @Override public org.bukkit.Difficulty getDifficulty() {
        return org.bukkit.Difficulty.getByValue(getHandle().getDifficulty().getId());
    }
    @Override public void setDifficulty(org.bukkit.Difficulty difficulty) {
        java.util.Objects.requireNonNull(difficulty, "difficulty");
        requireWritable();
        var world = getHandle();
        var owned = dev.meldrite.v1201.compat.NativeWorldLifecycle.data(world);
        if (owned == null) world.getServer().setDifficulty(net.minecraft.world.Difficulty.byId(difficulty.getValue()), true);
        else {
            owned.data().setDifficulty(net.minecraft.world.Difficulty.byId(difficulty.getValue()));
            world.setSpawnSettings(difficulty != org.bukkit.Difficulty.PEACEFUL && world.getServer().isSpawningMonsters(),
                    world.getServer().isSpawningAnimals());
            var packet = new net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket(world.getDifficulty(), owned.data().isDifficultyLocked());
            for (var player : world.players()) if (player.connection != null) player.connection.send(packet);
        }
    }
    @Override public boolean getPVP() { return getHandle().getServer().isPvpAllowed(); }
    @Override public void setPVP(boolean pvp) { requireWritable(); getHandle().getServer().setPvpAllowed(pvp); }
    @Override public boolean isHardcore() { return getHandle().getLevelData().isHardcore(); }
    @Override public void setHardcore(boolean hardcore) {
        requireWritable();
        Object data = getHandle().getLevelData();
        if (data.getClass() == net.minecraft.world.level.storage.DerivedLevelData.class) {
            data = ((dev.meldrite.v1201.hook.DerivedLevelDataAccessMixin) data).meldrite$worldData();
        }
        if (!(data instanceof dev.meldrite.v1201.hook.LevelPropertiesAccessMixin properties)) {
            throw new UnsupportedOperationException("NATIVE_HARDCORE_SETTINGS_UNSUPPORTED: " + data.getClass().getName());
        }
        var info = properties.meldrite$levelInfo();
        properties.meldrite$levelInfo(new net.minecraft.world.level.LevelSettings(
                info.levelName(), info.gameType(), hardcore, info.difficulty(),
                info.allowCommands(), info.gameRules(), info.getDataConfiguration()));
    }
    @Override public boolean getKeepSpawnInMemory() { return dev.meldrite.v1201.compat.NativeWorldSettings.getKeepSpawnInMemory(getHandle()); }
    @Override public void setKeepSpawnInMemory(boolean keepLoaded) { requireWritable(); dev.meldrite.v1201.compat.NativeWorldSettings.setKeepSpawnInMemory(getHandle(), keepLoaded); }
    @Override public int getSpawnLimit(org.bukkit.entity.SpawnCategory category) { return dev.meldrite.v1201.compat.NativeWorldSettings.getSpawnLimit(getHandle(), category); }
    @Override public void setSpawnLimit(org.bukkit.entity.SpawnCategory category, int limit) { requireWritable(); dev.meldrite.v1201.compat.NativeWorldSettings.setSpawnLimit(getHandle(), category, limit); }
    @Override public long getTicksPerSpawns(org.bukkit.entity.SpawnCategory category) { return dev.meldrite.v1201.compat.NativeWorldSettings.getTicksPerSpawns(getHandle(), category); }
    @Override public void setTicksPerSpawns(org.bukkit.entity.SpawnCategory category, int ticks) { requireWritable(); dev.meldrite.v1201.compat.NativeWorldSettings.setTicksPerSpawns(getHandle(), category, ticks); }
    @Override public int getMonsterSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.MONSTER); }
    @Override public void setMonsterSpawnLimit(int limit) { setSpawnLimit(org.bukkit.entity.SpawnCategory.MONSTER, limit); }
    @Override public int getAnimalSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.ANIMAL); }
    @Override public void setAnimalSpawnLimit(int limit) { setSpawnLimit(org.bukkit.entity.SpawnCategory.ANIMAL, limit); }
    @Override public int getWaterAnimalSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_ANIMAL); }
    @Override public void setWaterAnimalSpawnLimit(int limit) { setSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_ANIMAL, limit); }
    @Override public int getWaterAmbientSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_AMBIENT); }
    @Override public void setWaterAmbientSpawnLimit(int limit) { setSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_AMBIENT, limit); }
    @Override public int getWaterUndergroundCreatureSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_UNDERGROUND_CREATURE); }
    @Override public void setWaterUndergroundCreatureSpawnLimit(int limit) { setSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_UNDERGROUND_CREATURE, limit); }
    @Override public int getAmbientSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.AMBIENT); }
    @Override public void setAmbientSpawnLimit(int limit) { setSpawnLimit(org.bukkit.entity.SpawnCategory.AMBIENT, limit); }
    @Override public long getTicksPerAnimalSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.ANIMAL); }
    @Override public void setTicksPerAnimalSpawns(int ticks) { setTicksPerSpawns(org.bukkit.entity.SpawnCategory.ANIMAL, ticks); }
    @Override public long getTicksPerMonsterSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.MONSTER); }
    @Override public void setTicksPerMonsterSpawns(int ticks) { setTicksPerSpawns(org.bukkit.entity.SpawnCategory.MONSTER, ticks); }
    @Override public long getTicksPerWaterSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_ANIMAL); }
    @Override public void setTicksPerWaterSpawns(int ticks) { setTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_ANIMAL, ticks); }
    @Override public long getTicksPerWaterAmbientSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_AMBIENT); }
    @Override public void setTicksPerWaterAmbientSpawns(int ticks) { setTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_AMBIENT, ticks); }
    @Override public long getTicksPerWaterUndergroundCreatureSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_UNDERGROUND_CREATURE); }
    @Override public void setTicksPerWaterUndergroundCreatureSpawns(int ticks) { setTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_UNDERGROUND_CREATURE, ticks); }
    @Override public long getTicksPerAmbientSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.AMBIENT); }
    @Override public void setTicksPerAmbientSpawns(int ticks) { setTicksPerSpawns(org.bukkit.entity.SpawnCategory.AMBIENT, ticks); }
    @Override public boolean getAllowAnimals() {
        return ((dev.meldrite.v1201.hook.ServerChunkManagerSpawnOptionsAccess) getHandle().getChunkSource()).meldrite$spawnAnimals();
    }
    @Override public boolean getAllowMonsters() {
        return ((dev.meldrite.v1201.hook.ServerChunkManagerSpawnOptionsAccess) getHandle().getChunkSource()).meldrite$spawnMonsters();
    }
    @Override public void setSpawnFlags(boolean allowMonsters, boolean allowAnimals) {
        requireWritable(); getHandle().getChunkSource().setSpawnSettings(allowMonsters, allowAnimals);
    }
    @Override public java.util.Collection<org.bukkit.Material> getInfiniburn() {
        var tag = getHandle().dimensionType().infiniburn();
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTagOrEmpty(tag);
        var result = new java.util.LinkedHashSet<org.bukkit.Material>();
        blocks.forEach(entry -> result.add(org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers.getMaterial(entry.value())));
        return java.util.Collections.unmodifiableSet(result);
    }
    @Override public java.util.Set<org.bukkit.FeatureFlag> getFeatureFlags() {
        var enabled = getHandle().enabledFeatures();
        var result = new java.util.LinkedHashSet<org.bukkit.FeatureFlag>();
        for (var id : net.minecraft.world.flag.FeatureFlags.REGISTRY.toNames(enabled)) {
            var flag = org.bukkit.craftbukkit.v1_20_R1.CraftFeatureFlag.getFromNMS(new org.bukkit.NamespacedKey(id.getNamespace(), id.getPath()));
            if (flag != null && enabled.contains(flag.getHandle())) result.add(flag);
        }
        return java.util.Collections.unmodifiableSet(result);
    }

    @Override public long getTime() {
        return Math.floorMod(getHandle().getDayTime(), 24000L);
    }

    @Override public boolean isDayTime() { return getHandle().isDay(); }

    @Override public void setTime(long time) {
        long current = getFullTime();
        long margin = Math.floorMod(time - current, 24000L);
        setFullTime(current + margin);
    }

    @Override public long getFullTime() { return getHandle().getDayTime(); }

    @Override public void setFullTime(long time) {
        requireWritable();
        var world = getHandle();
        var event = new org.bukkit.event.world.TimeSkipEvent(this, org.bukkit.event.world.TimeSkipEvent.SkipReason.CUSTOM, time - world.getDayTime());
        context.server().getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        world.setDayTime(world.getDayTime() + event.getSkipAmount());
        for (var player : world.players()) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(
                    world.getGameTime(), world.getDayTime(), world.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)));
        }
    }

    @Override public long getGameTime() { return getHandle().getGameTime(); }

    @Override public io.papermc.paper.world.MoonPhase getMoonPhase() {
        return io.papermc.paper.world.MoonPhase.getPhase(getHandle().getMoonPhase());
    }

    @Override public boolean lineOfSightExists(org.bukkit.Location from, org.bukkit.Location to) {
        var world = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        return dev.meldrite.v1201.compat.NativeRegionQueries.lineOfSightExists(world, this, from, to);
    }

    @Override public boolean hasCollisionsIn(org.bukkit.util.BoundingBox box) {
        var world = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        return dev.meldrite.v1201.compat.NativeRegionQueries.hasCollisionsIn(world, box);
    }

    @Override public org.bukkit.Location getSpawnLocation() {
        var pos = getHandle().getSharedSpawnPos();
        return new org.bukkit.Location(this, pos.getX(), pos.getY(), pos.getZ(), getHandle().getSharedSpawnAngle(), 0);
    }

    @Override public boolean setSpawnLocation(org.bukkit.Location location) {
        java.util.Objects.requireNonNull(location).checkFinite();
        if (location.getWorld() != this) return false;
        requireWritable();
        var previous = getSpawnLocation();
        getHandle().setDefaultSpawnPos(new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()), location.getYaw());
        context.server().getPluginManager().callEvent(new org.bukkit.event.world.SpawnChangeEvent(this, previous));
        return true;
    }
    @Override public boolean setSpawnLocation(int x, int y, int z, float angle) { return setSpawnLocation(new org.bukkit.Location(this, x, y, z, angle, 0)); }
    @Override public boolean setSpawnLocation(int x, int y, int z) { return setSpawnLocation(x, y, z, 0); }

    @Override public java.util.List<org.bukkit.entity.Player> getPlayers() {
        return getHandle().players().stream()
                .map(entity -> (org.bukkit.entity.Player) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    public Iterable<net.minecraft.world.entity.Entity> getNMSEntities() { return getHandle().getAllEntities(); }
    @Override public org.bukkit.util.RayTraceResult rayTraceEntities(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance) {
        return rayTraceEntities(start, direction, distance, 0, null);
    }
    @Override public org.bukkit.util.RayTraceResult rayTraceEntities(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance,
            double raySize) {
        return rayTraceEntities(start, direction, distance, raySize, null);
    }
    @Override public org.bukkit.util.RayTraceResult rayTraceEntities(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance,
            java.util.function.Predicate<org.bukkit.entity.Entity> filter) {
        return rayTraceEntities(start, direction, distance, 0, filter);
    }
    @Override public org.bukkit.util.RayTraceResult rayTraceEntities(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance,
            double raySize, java.util.function.Predicate<org.bukkit.entity.Entity> filter) {
        if (start == null || start.getWorld() != this) throw new IllegalArgumentException("Ray start must be in this world");
        start.checkFinite();
        if (direction == null) throw new IllegalArgumentException("Ray direction is required");
        direction.checkFinite();
        if (!(direction.lengthSquared() > 0)) throw new IllegalArgumentException("Ray direction must be nonzero");
        if (!Double.isFinite(distance) || !Double.isFinite(raySize)) throw new IllegalArgumentException("Ray distance and size must be finite");
        if (distance < 0) return null;
        var from = start.toVector();
        var offset = direction.clone().normalize().multiply(distance);
        var bounds = org.bukkit.util.BoundingBox.of(from, from).expandDirectional(offset).expand(raySize);
        org.bukkit.util.RayTraceResult nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (var entity : getNearbyEntities(bounds, filter)) {
            var hit = entity.getBoundingBox().expand(raySize).rayTrace(from, direction, distance);
            if (hit == null) continue;
            double hitDistance = from.distanceSquared(hit.getHitPosition());
            if (hitDistance < nearestDistance) {
                nearestDistance = hitDistance;
                nearest = new org.bukkit.util.RayTraceResult(hit.getHitPosition(), entity, hit.getHitBlockFace());
            }
        }
        return nearest;
    }
    @Override public org.bukkit.util.RayTraceResult rayTrace(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance,
            org.bukkit.FluidCollisionMode fluid, boolean ignorePassableBlocks, double raySize,
            java.util.function.Predicate<org.bukkit.entity.Entity> filter) {
        var blockHit = rayTraceBlocks(start, direction, distance, fluid, ignorePassableBlocks);
        double limit = blockHit == null ? distance : start.toVector().distance(blockHit.getHitPosition());
        var entityHit = rayTraceEntities(start, direction, limit, raySize, filter);
        if (blockHit == null) return entityHit;
        if (entityHit == null) return blockHit;
        return start.toVector().distanceSquared(entityHit.getHitPosition()) < limit * limit ? entityHit : blockHit;
    }
    @Override public org.bukkit.util.RayTraceResult rayTraceBlocks(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance) {
        return rayTraceBlocks(start, direction, distance, org.bukkit.FluidCollisionMode.NEVER, false);
    }
    @Override public org.bukkit.util.RayTraceResult rayTraceBlocks(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance,
            org.bukkit.FluidCollisionMode fluid) {
        return rayTraceBlocks(start, direction, distance, fluid, false);
    }
    @Override public org.bukkit.util.RayTraceResult rayTraceBlocks(org.bukkit.Location start, org.bukkit.util.Vector direction, double distance,
            org.bukkit.FluidCollisionMode fluid, boolean ignorePassableBlocks) {
        if (start == null || start.getWorld() != this) throw new IllegalArgumentException("Ray start must be in this world");
        start.checkFinite();
        if (direction == null) throw new IllegalArgumentException("Ray direction is required");
        direction.checkFinite();
        if (!(direction.lengthSquared() > 0)) throw new IllegalArgumentException("Ray direction must be nonzero");
        if (fluid == null) throw new IllegalArgumentException("Fluid mode is required");
        if (!Double.isFinite(distance)) throw new IllegalArgumentException("Ray distance must be finite");
        if (distance < 0) return null;
        var world = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        var offset = direction.clone().normalize().multiply(distance);
        var from = new net.minecraft.world.phys.Vec3(start.getX(), start.getY(), start.getZ());
        var to = from.add(offset.getX(), offset.getY(), offset.getZ());
        var handling = switch (fluid) {
            case NEVER -> net.minecraft.world.level.ClipContext.Fluid.NONE;
            case SOURCE_ONLY -> net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY;
            case ALWAYS -> net.minecraft.world.level.ClipContext.Fluid.ANY;
        };
        var shape = ignorePassableBlocks ? net.minecraft.world.level.ClipContext.Block.COLLIDER : net.minecraft.world.level.ClipContext.Block.OUTLINE;
        var hit = world.clip(new net.minecraft.world.level.ClipContext(from, to, shape, handling, null));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return null;
        var pos = hit.getBlockPos(); var point = hit.getLocation();
        return new org.bukkit.util.RayTraceResult(new org.bukkit.util.Vector(point.x, point.y, point.z),
                getBlockAt(pos.getX(), pos.getY(), pos.getZ()), org.bukkit.block.BlockFace.valueOf(hit.getDirection().name()));
    }
    @Override public java.util.List<org.bukkit.entity.Entity> getEntities() {
        return collectEntities(org.bukkit.entity.Entity.class);
    }
    @Override public java.util.List<org.bukkit.entity.LivingEntity> getLivingEntities() {
        return collectEntities(org.bukkit.entity.LivingEntity.class);
    }
    @Override public org.bukkit.entity.Entity getEntity(java.util.UUID uuid) {
        java.util.Objects.requireNonNull(uuid, "uuid");
        var entity = getHandle().getEntity(uuid);
        return entity == null ? null : dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity);
    }
    @Override public int getEntityCount() {
        var world = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        if (((WorldBukkitAccess) world).meldrite$canCountVisibleEntities()) {
            var manager = ((dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin) world).meldrite$entityManager();
            return ((dev.meldrite.v1201.compat.NativeEntitySectionAccess) manager).meldrite$visibleEntityCount();
        }
        int count = 0;
        for (var entity : world.getAllEntities()) if (!entity.isRemoved()) count++;
        return count;
    }
    @Override public <T extends org.bukkit.entity.Entity> java.util.Collection<T> getEntitiesByClass(Class<T> type) {
        return collectEntities(java.util.Objects.requireNonNull(type, "type"));
    }
    @Override public <T extends org.bukkit.entity.Entity> java.util.Collection<T> getEntitiesByClass(Class<T>... types) {
        return collectEntities(types, entity -> {
            for (Class<T> type : types) {
                if (type.isInstance(entity)) return type.cast(entity);
            }
            return null;
        });
    }
    @Override public java.util.Collection<org.bukkit.entity.Entity> getEntitiesByClasses(Class<?>... types) {
        return collectEntities(types, entity -> matchesAny(entity, types) ? entity : null);
    }
    private <T extends org.bukkit.entity.Entity> java.util.List<T> collectEntities(Class<T> type) {
        Class<?> nativeType = nativeQueryType(type);
        var result = new java.util.ArrayList<T>();
        var world = getHandle();
        Iterable<? extends net.minecraft.world.entity.Entity> candidates =
                nativeType == net.minecraft.server.level.ServerPlayer.class && world.getServer().isSameThread()
                ? world.players() : world.getAllEntities();
        for (var nativeEntity : candidates) {
            if (nativeType != null && !nativeType.isInstance(nativeEntity)) continue;
            var entity = dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(nativeEntity);
            if (type.isInstance(entity) && entity.isValid()) result.add(type.cast(entity));
        }
        return result;
    }
    private <T extends org.bukkit.entity.Entity> java.util.List<T> collectEntities(Class<?>[] types,
            java.util.function.Function<org.bukkit.entity.Entity, T> match) {
        java.util.Objects.requireNonNull(types, "types");
        if (types.length == 0) return new java.util.ArrayList<>();
        var nativeTypes = new Class<?>[types.length];
        boolean filterNative = true;
        boolean playersOnly = true;
        for (int i = 0; i < types.length; i++) {
            nativeTypes[i] = nativeQueryType(java.util.Objects.requireNonNull(types[i], "type"));
            filterNative &= nativeTypes[i] != null;
            playersOnly &= nativeTypes[i] == net.minecraft.server.level.ServerPlayer.class;
        }
        var world = getHandle();
        Iterable<? extends net.minecraft.world.entity.Entity> nativeEntities = playersOnly && world.getServer().isSameThread()
                ? world.players() : world.getAllEntities();
        var result = new java.util.ArrayList<T>();
        for (var nativeEntity : nativeEntities) {
            if (filterNative && !matchesAny(nativeEntity, nativeTypes)) continue;
            var entity = dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(nativeEntity);
            T matched = match.apply(entity);
            if (matched != null && entity.isValid()) result.add(matched);
        }
        return result;
    }
    private static boolean matchesAny(Object entity, Class<?>[] types) {
        for (Class<?> type : types) if (type.isInstance(entity)) return true;
        return false;
    }
    private static Class<?> nativeQueryType(Class<?> type) {
        // These Bukkit families can only be backed by the corresponding native hierarchy.
        if (org.bukkit.entity.Item.class.isAssignableFrom(type)) return net.minecraft.world.entity.item.ItemEntity.class;
        if (org.bukkit.entity.Player.class.isAssignableFrom(type)) return net.minecraft.server.level.ServerPlayer.class;
        if (org.bukkit.entity.LivingEntity.class.isAssignableFrom(type)) return net.minecraft.world.entity.LivingEntity.class;
        return null;
    }
    @Override public java.util.Collection<org.bukkit.entity.Entity> getNearbyEntities(org.bukkit.Location location, double x, double y, double z) {
        return getNearbyEntities(location, x, y, z, null);
    }
    @Override public java.util.Collection<org.bukkit.entity.Entity> getNearbyEntities(org.bukkit.Location location, double x, double y, double z,
            java.util.function.Predicate<org.bukkit.entity.Entity> filter) {
        java.util.Objects.requireNonNull(location, "location").checkFinite();
        if (location.getWorld() != this) throw new IllegalArgumentException("Location is in a different world");
        return getNearbyEntities(org.bukkit.util.BoundingBox.of(location, x, y, z), filter);
    }
    @Override public java.util.Collection<org.bukkit.entity.Entity> getNearbyEntities(org.bukkit.util.BoundingBox box) { return getNearbyEntities(box, null); }
    @Override public java.util.Collection<org.bukkit.entity.Entity> getNearbyEntities(org.bukkit.util.BoundingBox box,
            java.util.function.Predicate<org.bukkit.entity.Entity> filter) {
        java.util.Objects.requireNonNull(box, "box");
        var world = getHandle();
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        var bounds = new net.minecraft.world.phys.AABB(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
        var result = new java.util.ArrayList<org.bukkit.entity.Entity>();
        for (var nativeEntity : world.getEntities((net.minecraft.world.entity.Entity) null, bounds, entity -> true)) {
            var entity = dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(nativeEntity);
            if (filter == null || filter.test(entity)) result.add(entity);
        }
        return result;
    }

    private net.minecraft.world.level.storage.ServerLevelData properties() {
        var properties = ((dev.meldrite.v1201.hook.ServerWorldPropertiesPaperAccessMixin) getHandle()).meldrite$properties();
        // Vanilla dimensions read their weather from the wrapped owner. Apply Bukkit
        // writes to that same persisted data instead of DerivedLevelData's no-op setters.
        while (properties.getClass() == net.minecraft.world.level.storage.DerivedLevelData.class) {
            properties = ((dev.meldrite.v1201.hook.DerivedLevelDataAccessMixin) properties).meldrite$wrapped();
        }
        return properties;
    }
    @Override public boolean hasStorm() { return properties().isRaining(); }
    @Override public void setStorm(boolean storm) {
        requireWritable();
        if (hasStorm() != storm) {
            var event = new org.bukkit.event.weather.WeatherChangeEvent(this, storm, org.bukkit.event.weather.WeatherChangeEvent.Cause.PLUGIN);
            context.server().getPluginManager().callEvent(event);
            if (!event.isCancelled()) properties().setRaining(storm);
        }
        setWeatherDuration(0); setClearWeatherDuration(0);
    }
    @Override public boolean isThundering() { return properties().isThundering(); }
    @Override public void setThundering(boolean thunder) {
        requireWritable();
        if (isThundering() != thunder) {
            var event = new org.bukkit.event.weather.ThunderChangeEvent(this, thunder, org.bukkit.event.weather.ThunderChangeEvent.Cause.PLUGIN);
            context.server().getPluginManager().callEvent(event);
            if (!event.isCancelled()) properties().setThundering(thunder);
        }
        setThunderDuration(0); setClearWeatherDuration(0);
    }
    @Override public int getWeatherDuration() { return properties().getRainTime(); }
    @Override public void setWeatherDuration(int duration) { requireWritable(); properties().setRainTime(duration); }
    @Override public int getThunderDuration() { return properties().getThunderTime(); }
    @Override public void setThunderDuration(int duration) { requireWritable(); properties().setThunderTime(duration); }
    @Override public int getClearWeatherDuration() { return properties().getClearWeatherTime(); }
    @Override public void setClearWeatherDuration(int duration) { requireWritable(); properties().setClearWeatherTime(duration); }
    @Override public boolean isClearWeather() { return !hasStorm() && !isThundering(); }
    @Override public long getSeed() { return getHandle().getSeed(); }
    @Override public int getSeaLevel() { return getHandle().getSeaLevel(); }

    public void requireWritable() { if (!getHandle().getServer().isSameThread()) throw new IllegalStateException("ASYNC_WORLD_WRITE"); }

    private record RuleDefinition(net.minecraft.world.level.GameRules.Key<?> key, net.minecraft.world.level.GameRules.Type<?> type) { }
    private static java.util.Map<String, RuleDefinition> gameRules() {
        var result = new java.util.LinkedHashMap<String, RuleDefinition>();
        net.minecraft.world.level.GameRules.visitGameRuleTypes(new net.minecraft.world.level.GameRules.GameRuleTypeVisitor() {
            @Override public <T extends net.minecraft.world.level.GameRules.Value<T>> void visit(net.minecraft.world.level.GameRules.Key<T> key, net.minecraft.world.level.GameRules.Type<T> type) { result.put(key.getId(), new RuleDefinition(key, type)); }
        });
        return result;
    }

    @Override public String[] getGameRules() { return gameRules().keySet().toArray(String[]::new); }
    @Override public boolean isGameRule(String rule) {
        if (rule == null || rule.isEmpty()) throw new IllegalArgumentException("Game rule cannot be null or empty");
        return gameRules().containsKey(rule);
    }
    @Override public String getGameRuleValue(String rule) {
        if (rule == null) return null;
        var key = gameRules().get(rule); if (key == null) return "";
        return getHandle().getGameRules().getRule(key.key()).serialize();
    }
    @Override public boolean setGameRuleValue(String rule, String value) {
        if (rule == null || value == null) return false;
        var key = gameRules().get(rule); if (key == null) return false;
        requireWritable();
        var bukkitRule = org.bukkit.GameRule.getByName(rule);
        if (bukkitRule != null) {
            var event = new io.papermc.paper.event.world.WorldGameRuleChangeEvent(this, null, bukkitRule, value);
            context.server().getPluginManager().callEvent(event);
            if (event.isCancelled()) return false;
            value = event.getValue();
        }
        var nativeRule = (dev.meldrite.v1201.hook.GameRulePaperAccessMixin) getHandle().getGameRules().getRule(key.key());
        nativeRule.meldrite$deserialize(value);
        nativeRule.meldrite$changed(getHandle().getServer());
        return true;
    }
    @Override public <T> T getGameRuleValue(org.bukkit.GameRule<T> rule) {
        java.util.Objects.requireNonNull(rule);
        var key = gameRules().get(rule.getName()); if (key == null) return null;
        var value = getHandle().getGameRules().getRule(key.key());
        if (value instanceof net.minecraft.world.level.GameRules.BooleanValue bool) return rule.getType().cast(bool.get());
        if (value instanceof net.minecraft.world.level.GameRules.IntegerValue integer) return rule.getType().cast(integer.get());
        throw new IllegalArgumentException("Unsupported native game rule: " + rule.getName());
    }
    @Override public <T> T getGameRuleDefault(org.bukkit.GameRule<T> rule) {
        java.util.Objects.requireNonNull(rule);
        var key = gameRules().get(rule.getName()); if (key == null) return null;
        var value = key.type().createRule();
        if (value instanceof net.minecraft.world.level.GameRules.BooleanValue bool) return rule.getType().cast(bool.get());
        if (value instanceof net.minecraft.world.level.GameRules.IntegerValue integer) return rule.getType().cast(integer.get());
        throw new IllegalArgumentException("Unsupported native game rule: " + rule.getName());
    }
    @Override public <T> boolean setGameRule(org.bukkit.GameRule<T> rule, T value) {
        java.util.Objects.requireNonNull(rule); java.util.Objects.requireNonNull(value);
        rule.getType().cast(value);
        return setGameRuleValue(rule.getName(), String.valueOf(value));
    }
}
