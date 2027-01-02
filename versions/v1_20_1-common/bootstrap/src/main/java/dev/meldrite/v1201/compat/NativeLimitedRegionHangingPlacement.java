package dev.meldrite.v1201.compat;

import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import it.unimi.dsi.fastutil.shorts.ShortList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariants;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.gameevent.GameEventListenerRegistry;
import net.minecraft.world.level.levelgen.BelowZeroRetrogen;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.TickContainerAccess;

/** Runs native hanging placement with queries bound to one detached generation owner. */
public final class NativeLimitedRegionHangingPlacement {
    private static final ThreadLocal<Placement> CURRENT = new ThreadLocal<>();
    private static final Direction[] SUPPORTS = {
            Direction.EAST, Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.UP, Direction.DOWN
    };

    private NativeLimitedRegionHangingPlacement() { }

    public interface HangingHook { }

    public interface KnotHook { }

    private static final class OutsideRegionException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        OutsideRegionException() {
            super("GENERATION_ENTITY_HANGING_QUERY_OUTSIDE_REGION");
        }
    }

    private static final class Placement {
        final NativeLimitedRegionEntities owner;
        final WorldGenLevel access;
        final BoundedReader reader;
        HangingEntity checking;

        Placement(NativeLimitedRegionEntities owner, WorldGenLevel access) {
            this.owner = owner;
            this.access = access;
            this.reader = new BoundedReader(this);
        }

        void requireScope() {
            owner.requireOpen();
            if (CURRENT.get() != this) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_PLACEMENT_SCOPE_MISSING");
            }
            NativeLimitedRegionEntities.requireCreationAccess(access);
            if (checking != null) NativeLimitedRegionEntities.guardMutation(checking);
        }

        void requireBounds(AABB box) {
            requireScope();
            if (!owner.containsPlacement(box)) throw new OutsideRegionException();
        }

        void requireBlock(BlockPos position) {
            requireBounds(new AABB(position));
        }
    }

    private record Geometry(AABB box, Vec3 position, BlockPos anchor, Direction direction, Object variant, boolean fixed) {
        static Geometry of(HangingEntity entity) {
            Object variant = entity instanceof Painting painting ? painting.getVariant() : null;
            boolean fixed = entity instanceof ItemFrame frame && frame.fixed;
            return new Geometry(entity.getBoundingBox(), entity.position(), entity.getPos().immutable(),
                    entity.getDirection(), variant, fixed);
        }
    }

    public static boolean survives(WorldGenLevel access, HangingEntity entity) {
        Objects.requireNonNull(entity, "entity");
        NativeLimitedRegionEntities owner = NativeLimitedRegionEntities.owner(entity);
        if (owner == null) throw new IllegalArgumentException("GENERATION_ENTITY_HANGING_OWNER_MISSING");
        return scoped(access, owner, () -> {
            requireHook(entity);
            return entity.survives();
        });
    }

    static HangingEntity create(WorldGenLevel access, BlockPos position,
            org.bukkit.entity.EntityType type, boolean randomize) {
        NativeLimitedRegionEntities.requireCreationAccess(access);
        return scoped(access, NativeLimitedRegionEntities.current(access), () -> {
            Placement placement = CURRENT.get();
            placement.requireBlock(position);
            if (type == org.bukkit.entity.EntityType.LEASH_HITCH) {
                var knot = new LeashFenceKnotEntity(access.getLevel(), position);
                requireHook(knot);
                if (knot.survives()) return knot;
            } else {
                for (Direction support : SUPPORTS) {
                    if (type == org.bukkit.entity.EntityType.PAINTING && support.getAxis().isVertical()) continue;
                    Direction facing = support.getOpposite();
                    if (type == org.bukkit.entity.EntityType.PAINTING && randomize) {
                        if (!HangingHook.class.isAssignableFrom(Painting.class)) {
                            throw new IllegalStateException("GENERATION_ENTITY_HANGING_PLACEMENT_MIXIN_MISSING");
                        }
                        // Native selection retains placeable tags, maximum-area filtering and the entity RNG.
                        var painting = Painting.create(access.getLevel(), position, facing);
                        if (painting.isPresent()) {
                            requireHook(painting.get());
                            if (painting.get().survives()) return painting.get();
                        }
                        continue;
                    }
                    HangingEntity candidate = switch (type) {
                        case ITEM_FRAME -> new ItemFrame(access.getLevel(), position, facing);
                        case GLOW_ITEM_FRAME -> new GlowItemFrame(access.getLevel(), position, facing);
                        case PAINTING -> new Painting(access.getLevel(), position, facing,
                                BuiltInRegistries.PAINTING_VARIANT.getHolder(PaintingVariants.KEBAB).orElseThrow());
                        default -> throw new IllegalArgumentException("GENERATION_ENTITY_NOT_HANGING " + type);
                    };
                    requireHook(candidate);
                    if (candidate.survives()) return candidate;
                }
            }
            throw new UnsupportedOperationException("GENERATION_ENTITY_HANGING_NO_BOUNDED_ATTACHMENT " + type + " " + position);
        });
    }

    private static <T> T scoped(WorldGenLevel supplied, NativeLimitedRegionEntities owner, Supplier<T> action) {
        Objects.requireNonNull(supplied, "access");
        Objects.requireNonNull(owner, "owner").requireOpen();
        return owner.operation(() -> {
            NativeLimitedRegionEntities.requireCreationAccess(supplied);
            if (NativeLimitedRegionEntities.current(supplied) != owner) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_FOREIGN_ACCESS");
            }
            if (CURRENT.get() != null) throw new IllegalStateException("GENERATION_ENTITY_HANGING_REENTRANT_PLACEMENT");
            CURRENT.set(new Placement(owner, supplied));
            try { return action.get(); }
            finally { CURRENT.remove(); }
        });
    }

    private static void requireHook(HangingEntity entity) {
        boolean installed = entity instanceof LeashFenceKnotEntity
                ? entity instanceof KnotHook
                : entity instanceof HangingHook;
        if (!installed) throw new IllegalStateException("GENERATION_ENTITY_HANGING_PLACEMENT_MIXIN_MISSING");
    }

    /** Called around the native method so a too-large painting candidate can be rejected independently. */
    public static boolean evaluate(HangingEntity entity, BooleanSupplier original) {
        if (NativeLimitedRegionEntities.owner(entity) == null) return original.getAsBoolean();
        Placement placement = placement(entity, false);
        if (placement.checking != null) throw new IllegalStateException("GENERATION_ENTITY_HANGING_REENTRANT_SURVIVAL");
        Geometry geometry = Geometry.of(entity);
        placement.checking = entity;
        try {
            placement.requireBounds(geometry.box());
            return original.getAsBoolean();
        } catch (OutsideRegionException outside) {
            return false;
        } finally {
            placement.checking = null;
            NativeLimitedRegionEntities.guardMutation(entity);
            if (entity.isRemoved() || !geometry.equals(Geometry.of(entity))) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHANGED_DURING_PLACEMENT");
            }
        }
    }

    private static Placement placement(HangingEntity entity, boolean query) {
        NativeLimitedRegionEntities.guardMutation(entity);
        Placement placement = CURRENT.get();
        if (placement == null || NativeLimitedRegionEntities.owner(entity) != placement.owner
                || query && placement.checking != entity || entity.isRemoved()) {
            throw new IllegalStateException("GENERATION_ENTITY_HANGING_PLACEMENT_SCOPE_MISSING");
        }
        return placement;
    }

    public static boolean noCollision(HangingEntity entity) {
        return placement(entity, true).reader.noCollision(entity);
    }

    public static BlockState blockState(HangingEntity entity, BlockPos position) {
        Placement placement = placement(entity, true);
        placement.requireBlock(position);
        return placement.access.getBlockState(position);
    }

    public static LevelReader supportAccess(HangingEntity entity, BlockPos position) {
        Placement placement = placement(entity, true);
        placement.requireBlock(position);
        return placement.reader;
    }

    public static List<Entity> entities(HangingEntity entity, Entity except, AABB box,
            Predicate<? super Entity> predicate) {
        Placement placement = placement(entity, true);
        placement.requireBounds(box);
        return placement.owner.query(except, box, predicate);
    }

    /** Keeps native collision and support callbacks on the generation region's reader. */
    private static final class BoundedReader implements LevelReader {
        private final Placement placement;
        private LevelLightEngine lightEngine;

        BoundedReader(Placement placement) { this.placement = placement; }

        @Override public WorldBorder getWorldBorder() {
            placement.requireScope();
            return placement.access.getWorldBorder();
        }

        @Override public int getHeight() {
            placement.requireScope();
            return placement.access.getHeight();
        }

        @Override public int getMinBuildHeight() {
            placement.requireScope();
            return placement.access.getMinBuildHeight();
        }

        @Override
        public BlockGetter getChunkForCollisions(int x, int z) {
            placement.requireScope();
            // BlockCollisions fetches individual cells from this view, never an unbounded native chunk.
            return this;
        }

        @Override
        public BlockState getBlockState(BlockPos position) {
            placement.requireBlock(position);
            return placement.access.getBlockState(position);
        }

        @Override
        public FluidState getFluidState(BlockPos position) {
            placement.requireBlock(position);
            return placement.access.getFluidState(position);
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos position) {
            placement.requireBlock(position);
            ChunkAccess snapshot = getChunk(SectionPos.blockToSectionCoord(position.getX()),
                    SectionPos.blockToSectionCoord(position.getZ()), ChunkStatus.EMPTY, true);
            return snapshot.getBlockEntity(position);
        }

        @Override
        public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
            placement.requireScope();
            if (box.getSize() < 1.0E-7) return List.of();
            AABB search = box.inflate(1.0E-7);
            placement.requireBounds(search);
            Predicate<Entity> predicate = entity == null ? EntitySelector.CAN_BE_COLLIDED_WITH
                    : EntitySelector.NO_SPECTATORS.and(entity::canCollideWith);
            return placement.owner.query(entity, search, predicate).stream()
                    .map(other -> Shapes.create(other.getBoundingBox())).toList();
        }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean create) {
            placement.requireScope();
            Objects.requireNonNull(status, "status");
            if (!containsChunk(x, z)) {
                if (!create) return null;
                throw new OutsideRegionException();
            }
            // Preserve WorldGenRegion's status/missing-chunk contract without requesting new generation.
            ChunkAccess source = placement.access.getChunk(x, z, status, create);
            if (source == null) return null;
            if (source.getPos().x != x || source.getPos().z != z) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_FOREIGN_CHUNK");
            }
            if (!source.getStatus().isOrAfter(status)) {
                if (!create) return null;
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHUNK_STATUS " + status + " " + source.getStatus());
            }
            return ChunkSnapshot.capture(placement, source);
        }

        @Override
        public boolean hasChunk(int x, int z) {
            placement.requireScope();
            return containsChunk(x, z) && placement.access.hasChunk(x, z);
        }

        private boolean containsChunk(int x, int z) {
            double minX = (double) x * 16;
            double minZ = (double) z * 16;
            AABB column = new AABB(minX, getMinBuildHeight(), minZ, minX + 16, getMaxBuildHeight(), minZ + 16);
            return placement.owner.containsPlacement(column);
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            placement.requireBounds(new AABB(x, getMinBuildHeight(), z, (double) x + 1,
                    getMaxBuildHeight(), (double) z + 1));
            return placement.access.getHeight(type, x, z);
        }

        @Override public int getSkyDarken() {
            placement.requireScope();
            return placement.access.getSkyDarken();
        }

        @Override public BiomeManager getBiomeManager() {
            placement.requireScope();
            return placement.access.getBiomeManager().withDifferentSource(this);
        }

        private void requireQuart(int x, int y, int z) {
            double minX = (double) x * 4;
            double minY = (double) y * 4;
            double minZ = (double) z * 4;
            placement.requireBounds(new AABB(minX, minY, minZ, minX + 4, minY + 4, minZ + 4));
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            requireQuart(x, y, z);
            return placement.access.getNoiseBiome(x, y, z);
        }

        @Override
        public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
            requireQuart(x, y, z);
            return placement.access.getUncachedNoiseBiome(x, y, z);
        }

        @Override public boolean isClientSide() {
            placement.requireScope();
            return placement.access.isClientSide();
        }

        @Override public int getSeaLevel() {
            placement.requireScope();
            return placement.access.getSeaLevel();
        }

        @Override public DimensionType dimensionType() {
            placement.requireScope();
            return placement.access.dimensionType();
        }

        @Override public RegistryAccess registryAccess() {
            placement.requireScope();
            return placement.access.registryAccess();
        }

        @Override public FeatureFlagSet enabledFeatures() {
            placement.requireScope();
            return placement.access.enabledFeatures();
        }

        @Override public float getShade(Direction direction, boolean shade) {
            placement.requireScope();
            return placement.access.getShade(direction, shade);
        }

        @Override public LevelLightEngine getLightEngine() {
            placement.requireScope();
            if (lightEngine == null) lightEngine = new BoundedLightEngine(placement);
            return lightEngine;
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos position) {
            placement.requireBlock(position);
            return placement.access.getBrightness(layer, position);
        }

        @Override
        public int getRawBrightness(BlockPos position, int darken) {
            placement.requireBlock(position);
            return placement.access.getRawBrightness(position, darken);
        }

        @Override
        public boolean canSeeSky(BlockPos position) {
            placement.requireBlock(position);
            return placement.access.canSeeSky(position);
        }

        @Override
        public int getBlockTint(BlockPos position, ColorResolver resolver) {
            placement.requireBlock(position);
            return LevelReader.super.getBlockTint(position, resolver);
        }
    }

    /** Thread-owned terrain data transferred before worker queries touch a live neighbour. */
    static final class TerrainSnapshot {
        final ChunkPos position;
        final LevelHeightAccessor height;
        final LevelHeightAccessor generationHeight;
        final CompoundTag upgrade;
        final ChunkStatus status;
        final ChunkStatus highestStatus;
        final LevelChunkSection[] sections;
        final Map<Heightmap.Types, long[]> heightmaps = new LinkedHashMap<>();
        final ShortList[] processing;
        final SnapshotSkyLightSources sky;
        final Map<BlockPos, CompoundTag> pending = new LinkedHashMap<>();
        final Map<BlockPos, CompoundTag> saved = new LinkedHashMap<>();
        final Set<BlockEntity> originals = Collections.newSetFromMap(new IdentityHashMap<>());
        final long inhabited;
        final int maxLightLevel;
        final boolean live;
        final boolean upgrading;
        final boolean oldNoise;
        final boolean lightCorrect;
        final boolean unsaved;

        TerrainSnapshot(ChunkAccess source) {
            this.live = source instanceof LevelChunk;
            if (live) {
                LevelChunk full = (LevelChunk) source;
                if (!full.getLevel().getServer().isSameThread()) {
                    throw new IllegalStateException("GENERATION_ENTITY_HANGING_TERRAIN_SNAPSHOT_WRONG_THREAD");
                }
                if (source.getClass() != LevelChunk.class || full.getLevel().isDebug()) {
                    throw new UnsupportedOperationException("GENERATION_ENTITY_HANGING_CUSTOM_LIVE_CHUNK_SNAPSHOT "
                            + source.getClass().getName());
                }
            } else if (source.getClass() != ProtoChunk.class) {
                throw new UnsupportedOperationException("GENERATION_ENTITY_HANGING_UNKNOWN_CHUNK_SNAPSHOT "
                        + source.getClass().getName());
            }
            position = source.getPos();
            height = LevelHeightAccessor.create(source.getMinBuildHeight(), source.getHeight());
            LevelHeightAccessor generation = source.getHeightAccessorForGeneration();
            generationHeight = LevelHeightAccessor.create(generation.getMinBuildHeight(), generation.getHeight());
            upgrade = source.getUpgradeData().write().copy();
            status = source.getStatus();
            highestStatus = source.getHighestGeneratedStatus();
            inhabited = source.getInhabitedTime();
            upgrading = source.isUpgrading();
            oldNoise = source.isOldNoiseGeneration();
            maxLightLevel = source.getMaxLightLevel();
            lightCorrect = source.isLightCorrect();
            unsaved = source.isUnsaved();
            sections = ChunkSnapshot.copySections(source.getSections());
            if (sections.length != height.getSectionsCount()) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHUNK_SECTION_COUNT_MISMATCH");
            }
            for (var entry : source.getHeightmaps()) heightmaps.put(entry.getKey(), entry.getValue().getRawData().clone());
            ShortList[] nativeProcessing = source.getPostProcessing();
            processing = new ShortList[nativeProcessing.length];
            for (int i = 0; i < processing.length; i++) {
                if (nativeProcessing[i] != null) processing[i] = new ShortArrayList(nativeProcessing[i]);
            }
            sky = new SnapshotSkyLightSources(height, source.getSkyLightSources());
            Map<BlockPos, BlockEntity> nativeEntities = live
                    ? new LinkedHashMap<>(((LevelChunk) source).getBlockEntities())
                    : new LinkedHashMap<>(((ProtoChunk) source).getBlockEntities());
            originals.addAll(nativeEntities.values());
            for (BlockPos block : source.getBlockEntitiesPos()) {
                if (SectionPos.blockToSectionCoord(block.getX()) != position.x
                        || SectionPos.blockToSectionCoord(block.getZ()) != position.z || height.isOutsideBuildHeight(block)) {
                    throw new IllegalStateException("GENERATION_ENTITY_HANGING_FOREIGN_BLOCK_ENTITY " + block);
                }
                BlockEntity original = nativeEntities.get(block);
                if (original != null && original.isRemoved()) {
                    throw new IllegalStateException("GENERATION_ENTITY_HANGING_REMOVED_BLOCK_ENTITY " + block);
                }
                CompoundTag packed = source.getBlockEntityNbt(block);
                if (packed != null) pending.put(block.immutable(), packed.copy());
                CompoundTag tag = original == null ? packed : original.saveWithFullMetadata();
                if (tag == null || !BlockEntity.getPosFromTag(tag).equals(block)) {
                    throw new IllegalStateException("GENERATION_ENTITY_HANGING_BLOCK_ENTITY_NBT_MISSING_OR_FOREIGN " + block);
                }
                tag = tag.copy();
                if (live) tag.putBoolean("keepPacked", original == null);
                saved.put(block.immutable(), tag);
            }
            if (source.getStatus() != status) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHUNK_CHANGED_DURING_SNAPSHOT");
            }
        }

        void requireUnchanged(LevelChunk source) {
            if (!source.getLevel().getServer().isSameThread()) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_TERRAIN_SNAPSHOT_WRONG_THREAD");
            }
            var current = source.getSections();
            if (status != source.getStatus() || highestStatus != source.getHighestGeneratedStatus()
                    || lightCorrect != source.isLightCorrect() || maxLightLevel != source.getMaxLightLevel()
                    || sections.length != current.length) throw terrainConflict();
            int heights = 0;
            for (var entry : source.getHeightmaps()) {
                if (!Arrays.equals(heightmaps.get(entry.getKey()), entry.getValue().getRawData())) throw terrainConflict();
                heights++;
            }
            if (heights != heightmaps.size()) throw terrainConflict();
            // Compare directly against the primary-owned chunk. No second detached terrain copy.
            for (int index = 0; index < sections.length; index++) {
                LevelChunkSection before = sections[index];
                LevelChunkSection after = current[index];
                if (!sameEncoding(before.getStates(), after.getStates())) {
                    for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        if (before.getBlockState(x, y, z) != after.getBlockState(x, y, z)) throw terrainConflict();
                    }
                }
                for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                    if (before.getNoiseBiome(x, y, z) != after.getNoiseBiome(x, y, z)) throw terrainConflict();
                }
            }
            var currentSky = source.getSkyLightSources();
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                if (sky.getLowestSourceY(x, z) != currentSky.getLowestSourceY(x, z)) throw terrainConflict();
            }
            var positions = source.getBlockEntitiesPos();
            var liveEntities = source.getBlockEntities();
            if (positions.size() != saved.size()) throw terrainConflict();
            for (BlockPos block : positions) {
                var packed = source.getBlockEntityNbt(block);
                if (!java.util.Objects.equals(pending.get(block), packed)) throw terrainConflict();
                var original = liveEntities.get(block);
                if (original != null && original.isRemoved()) throw terrainConflict();
                var tag = original == null ? packed : original.saveWithFullMetadata();
                if (tag == null || !BlockEntity.getPosFromTag(tag).equals(block)) throw terrainConflict();
                if (original == null) tag = tag.copy(); // Never alter the native pending NBT.
                tag.putBoolean("keepPacked", original == null);
                if (!tag.equals(saved.get(block))) throw terrainConflict();
            }
            if (status != source.getStatus()) throw terrainConflict();
        }

        private static boolean sameEncoding(net.minecraft.world.level.chunk.PalettedContainer<BlockState> before,
                                            net.minecraft.world.level.chunk.PalettedContainer<BlockState> after) {
            var a = before.data;
            var b = after.data;
            if (a.storage().getBits() != b.storage().getBits()
                    || !Arrays.equals(a.storage().getRaw(), b.storage().getRaw())) return false;
            var ap = a.palette();
            var bp = b.palette();
            if (ap == bp) return true;
            int size = ap.getSize();
            if (size > 256 || size != bp.getSize()) return false;
            for (int i = 0; i < size; i++) if (ap.valueFor(i) != bp.valueFor(i)) return false;
            return true;
        }

        private IllegalStateException terrainConflict() {
            return new IllegalStateException("GENERATION_ENTITY_HANGING_TERRAIN_CONFLICT " + position);
        }
    }

    /** Exposes terrain snapshots without sharing mutable chunk sections or block entities. */
    private static final class ChunkSnapshot extends ChunkAccess {
        private final Placement placement;
        private final ChunkStatus status;
        private final ChunkStatus highestStatus;
        private final LevelHeightAccessor generationHeight;
        private final boolean upgrading;
        private final boolean oldNoise;
        private final int maxLightLevel;
        private final BlockState outsideBlock;
        private final Map<BlockPos, CompoundTag> savedBlockEntities = new LinkedHashMap<>();

        static ChunkSnapshot capture(Placement placement, ChunkAccess source) {
            LevelChunk live = NativeLimitedRegionLiveEntities.liveChunk(source);
            TerrainSnapshot snapshot;
            if (live != null && !placement.access.getLevel().getServer().isSameThread()) {
                NativeLimitedRegionLiveEntities.Context context = NativeLimitedRegionLiveEntities.current(placement.access.getLevel());
                if (context == null) throw new IllegalStateException("GENERATION_ENTITY_HANGING_TERRAIN_SNAPSHOT_MISSING");
                snapshot = context.snapshot(source).terrain();
            } else {
                snapshot = new TerrainSnapshot(live == null ? source : live);
            }
            if (snapshot.height.getMinBuildHeight() != placement.reader.getMinBuildHeight()
                    || snapshot.height.getHeight() != placement.reader.getHeight()) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHUNK_HEIGHT_MISMATCH");
            }
            Registry<Biome> biomes = placement.access.registryAccess().registryOrThrow(Registries.BIOME);
            return new ChunkSnapshot(placement, snapshot, biomes);
        }

        private ChunkSnapshot(Placement placement, TerrainSnapshot source, Registry<Biome> biomes) {
            super(source.position, new UpgradeData(source.upgrade.copy(), source.height), source.height,
                    biomes, source.inhabited, copySections(source.sections), null);
            this.placement = placement;
            this.status = source.status;
            this.highestStatus = source.highestStatus;
            this.generationHeight = source.generationHeight;
            this.upgrading = source.upgrading;
            this.oldNoise = source.oldNoise;
            this.maxLightLevel = source.maxLightLevel;
            this.outsideBlock = source.live ? Blocks.AIR.defaultBlockState() : Blocks.VOID_AIR.defaultBlockState();
            for (var entry : source.heightmaps.entrySet()) {
                Heightmap heightmap = new Heightmap(this, entry.getKey());
                heightmap.setRawData(this, entry.getKey(), entry.getValue().clone());
                heightmaps.put(entry.getKey(), heightmap);
            }
            ShortList[] processing = source.processing;
            if (processing.length != postProcessing.length) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHUNK_POST_PROCESSING_COUNT_MISMATCH");
            }
            for (int i = 0; i < processing.length; i++) {
                if (processing[i] != null) postProcessing[i] = new ShortArrayList(processing[i]);
            }
            this.skyLightSources = new SnapshotSkyLightSources(source.height, source.sky);
            captureBlockEntities(source);
            super.setLightCorrect(source.lightCorrect);
            super.setUnsaved(source.unsaved);
            placement.requireScope();
        }

        private static LevelChunkSection[] copySections(LevelChunkSection[] source) {
            LevelChunkSection[] result = new LevelChunkSection[source.length];
            for (int i = 0; i < source.length; i++) result[i] = copySection(source[i]);
            return result;
        }

        private static LevelChunkSection copySection(LevelChunkSection source) {
            if (source == null || source.getClass() != LevelChunkSection.class) {
                throw new UnsupportedOperationException("GENERATION_ENTITY_HANGING_CUSTOM_CHUNK_SECTION_SNAPSHOT");
            }
            PalettedContainer<Holder<Biome>> biomes = source.getBiomes().recreate();
            // recreate() supplies a fresh container with just its initial value, so copy every quart cell.
            for (int x = 0; x < 4; x++) {
                for (int y = 0; y < 4; y++) {
                    for (int z = 0; z < 4; z++) {
                        biomes.getAndSetUnchecked(x, y, z, source.getNoiseBiome(x, y, z));
                    }
                }
            }
            return new LevelChunkSection(source.getStates().copy(), biomes);
        }

        private void captureBlockEntities(TerrainSnapshot source) {
            for (var entry : source.saved.entrySet()) {
                BlockPos position = entry.getKey();
                placement.requireBlock(position);
                requireColumn(position.getX(), position.getZ());
                CompoundTag pending = source.pending.get(position);
                if (pending != null) pendingBlockEntities.put(position.immutable(), pending.copy());
                CompoundTag saved = entry.getValue().copy();
                savedBlockEntities.put(position.immutable(), saved);
                BlockState state = getBlockState(position);
                BlockEntity copy = copyBlockEntity(position.immutable(), state, saved, source.originals);
                if (copy != null) blockEntities.put(position.immutable(), copy);
            }
        }

        private static BlockEntity copyBlockEntity(BlockPos position, BlockState state, CompoundTag saved,
                Set<BlockEntity> originals) {
            boolean dummy = "DUMMY".equals(saved.getString("id"));
            BlockEntity copy;
            if (dummy) {
                // WorldGenRegion also treats a stale DUMMY on a non-BE block as absent.
                if (!state.hasBlockEntity()) return null;
                copy = ((EntityBlock) state.getBlock()).newBlockEntity(position, state);
            } else {
                ResourceLocation id = ResourceLocation.tryParse(saved.getString("id"));
                if (id == null) {
                    throw new IllegalStateException("GENERATION_ENTITY_HANGING_BLOCK_ENTITY_TYPE_INVALID " + position);
                }
                var type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(id).orElseThrow(() ->
                        new IllegalStateException("GENERATION_ENTITY_HANGING_BLOCK_ENTITY_TYPE_MISSING " + id));
                copy = type.create(position, state);
            }
            requireDetachedBlockEntity(copy, position, originals);
            // Use the native factory/load callbacks directly so their failures reach the generation caller.
            if (!dummy) copy.load(saved.copy());
            requireDetachedBlockEntity(copy, position, originals);
            return copy;
        }

        private static void requireDetachedBlockEntity(BlockEntity copy, BlockPos position, Set<BlockEntity> originals) {
            if (copy == null || originals.contains(copy) || copy.hasLevel() || !copy.getBlockPos().equals(position)) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_BLOCK_ENTITY_SNAPSHOT_NOT_DETACHED " + position);
            }
        }

        private void requireColumn(int x, int z) {
            placement.requireScope();
            if (SectionPos.blockToSectionCoord(x) != chunkPos.x || SectionPos.blockToSectionCoord(z) != chunkPos.z) {
                throw new OutsideRegionException();
            }
        }

        @Override public BlockState getBlockState(BlockPos position) {
            requireColumn(position.getX(), position.getZ());
            if (isOutsideBuildHeight(position)) return outsideBlock;
            LevelChunkSection section = sections[getSectionIndex(position.getY())];
            return section.hasOnlyAir() ? Blocks.AIR.defaultBlockState()
                    : section.getBlockState(position.getX() & 15, position.getY() & 15, position.getZ() & 15);
        }

        @Override public FluidState getFluidState(BlockPos position) {
            requireColumn(position.getX(), position.getZ());
            if (isOutsideBuildHeight(position)) return Fluids.EMPTY.defaultFluidState();
            LevelChunkSection section = sections[getSectionIndex(position.getY())];
            return section.hasOnlyAir() ? Fluids.EMPTY.defaultFluidState()
                    : section.getFluidState(position.getX() & 15, position.getY() & 15, position.getZ() & 15);
        }

        @Override public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            placement.requireScope();
            if (QuartPos.toSection(x) != chunkPos.x || QuartPos.toSection(z) != chunkPos.z) {
                throw new OutsideRegionException();
            }
            if (!highestStatus.isOrAfter(ChunkStatus.BIOMES)) {
                throw new IllegalStateException("Asking for biomes before we have biomes");
            }
            // Native ChunkAccess clamps vertical quart coordinates to the build range.
            return super.getNoiseBiome(x, y, z);
        }

        @Override public LevelChunkSection[] getSections() {
            placement.requireScope();
            return copySections(sections);
        }

        @Override public LevelChunkSection getSection(int index) {
            placement.requireScope();
            return copySection(sections[index]);
        }

        private Heightmap copyHeightmap(Heightmap.Types type, Heightmap source) {
            Heightmap copy = new Heightmap(this, type);
            long[] data = source.getRawData().clone();
            if (data.length != copy.getRawData().length) {
                throw new IllegalStateException("GENERATION_ENTITY_HANGING_CHUNK_HEIGHTMAP_SIZE_MISMATCH " + type);
            }
            copy.setRawData(this, type, data);
            return copy;
        }

        @Override public Collection<Map.Entry<Heightmap.Types, Heightmap>> getHeightmaps() {
            placement.requireScope();
            return heightmaps.entrySet().stream()
                    .map(entry -> Map.entry(entry.getKey(), copyHeightmap(entry.getKey(), entry.getValue()))).toList();
        }

        @Override public int getHeight(Heightmap.Types type, int x, int z) {
            placement.requireScope();
            Heightmap heightmap = heightmaps.get(Objects.requireNonNull(type, "type"));
            if (heightmap == null) {
                heightmap = new Heightmap(this, type);
                for (int localX = 0; localX < 16; localX++) {
                    for (int localZ = 0; localZ < 16; localZ++) {
                        for (int y = getMaxBuildHeight() - 1; y >= getMinBuildHeight(); y--) {
                            BlockState state = getBlockState(new BlockPos(chunkPos.getMinBlockX() + localX,
                                    y, chunkPos.getMinBlockZ() + localZ));
                            if (type.isOpaque().test(state)) {
                                heightmap.update(localX, y, localZ, state);
                                break;
                            }
                        }
                    }
                }
                heightmaps.put(type, heightmap);
            }
            return heightmap.getFirstAvailable(x & 15, z & 15) - 1;
        }

        @Override public BlockEntity getBlockEntity(BlockPos position) {
            requireColumn(position.getX(), position.getZ());
            return blockEntities.get(position);
        }

        @Override public CompoundTag getBlockEntityNbt(BlockPos position) {
            requireColumn(position.getX(), position.getZ());
            CompoundTag tag = pendingBlockEntities.get(position);
            return tag == null ? null : tag.copy();
        }

        @Override public CompoundTag getBlockEntityNbtForSaving(BlockPos position) {
            requireColumn(position.getX(), position.getZ());
            CompoundTag tag = savedBlockEntities.get(position);
            return tag == null ? null : tag.copy();
        }

        @Override public ShortList[] getPostProcessing() {
            placement.requireScope();
            ShortList[] copy = new ShortList[postProcessing.length];
            for (int i = 0; i < copy.length; i++) {
                if (postProcessing[i] != null) copy[i] = new ShortArrayList(postProcessing[i]);
            }
            return copy;
        }

        @Override public ChunkStatus getStatus() { placement.requireScope(); return status; }
        @Override public ChunkStatus getHighestGeneratedStatus() { placement.requireScope(); return highestStatus; }
        @Override public int getMaxLightLevel() { placement.requireScope(); return maxLightLevel; }
        @Override public ChunkSkyLightSources getSkyLightSources() { placement.requireScope(); return skyLightSources; }
        @Override public boolean isOldNoiseGeneration() { placement.requireScope(); return oldNoise; }
        @Override public boolean isUpgrading() { placement.requireScope(); return upgrading; }
        @Override public LevelHeightAccessor getHeightAccessorForGeneration() { placement.requireScope(); return generationHeight; }

        private UnsupportedOperationException unsupported(String operation) {
            placement.requireScope();
            return new UnsupportedOperationException("GENERATION_ENTITY_HANGING_CHUNK_SNAPSHOT_UNSUPPORTED " + operation);
        }

        @Override public BlockState setBlockState(BlockPos position, BlockState state, boolean moved) { throw unsupported("setBlockState"); }
        @Override public void setBlockEntity(BlockEntity entity) { throw unsupported("setBlockEntity"); }
        @Override public void addEntity(Entity entity) { throw unsupported("addEntity"); }
        @Override public void removeBlockEntity(BlockPos position) { throw unsupported("removeBlockEntity"); }
        @Override public void setBlockEntityNbt(CompoundTag tag) { throw unsupported("setBlockEntityNbt"); }
        @Override public void markPosForPostprocessing(BlockPos position) { throw unsupported("markPosForPostprocessing"); }
        @Override public void addPackedPostProcess(short packed, int section) { throw unsupported("addPackedPostProcess"); }
        @Override public void fillBiomesFromNoise(BiomeResolver resolver, Climate.Sampler sampler) { throw unsupported("fillBiomesFromNoise"); }
        @Override public void setHeightmap(Heightmap.Types type, long[] data) { throw unsupported("setHeightmap"); }
        @Override public Heightmap getOrCreateHeightmapUnprimed(Heightmap.Types type) { throw unsupported("getOrCreateHeightmapUnprimed"); }
        @Override public TickContainerAccess<Block> getBlockTicks() { throw unsupported("getBlockTicks"); }
        @Override public TickContainerAccess<Fluid> getFluidTicks() { throw unsupported("getFluidTicks"); }
        @Override public TicksToSave getTicksForSerialization() { throw unsupported("getTicksForSerialization"); }
        @Override public StructureStart getStartForStructure(Structure structure) { throw unsupported("getStartForStructure"); }
        @Override public Map<Structure, StructureStart> getAllStarts() { throw unsupported("getAllStarts"); }
        @Override public LongSet getReferencesForStructure(Structure structure) { throw unsupported("getReferencesForStructure"); }
        @Override public Map<Structure, LongSet> getAllReferences() { throw unsupported("getAllReferences"); }
        @Override public BlendingData getBlendingData() { throw unsupported("getBlendingData"); }
        @Override public BelowZeroRetrogen getBelowZeroRetrogen() { throw unsupported("getBelowZeroRetrogen"); }
        @Override public GameEventListenerRegistry getListenerRegistry(int section) { throw unsupported("getListenerRegistry"); }
        @Override public NoiseChunk getOrCreateNoiseChunk(Function<ChunkAccess, NoiseChunk> factory) { throw unsupported("getOrCreateNoiseChunk"); }
        @Override public BiomeGenerationSettings carverBiome(Supplier<BiomeGenerationSettings> factory) { throw unsupported("carverBiome"); }
    }

    /** Keeps the native initialized sky-source values without retaining its mutable height storage. */
    private static final class SnapshotSkyLightSources extends ChunkSkyLightSources {
        private final int[] lowest = new int[256];
        private final int highest;

        SnapshotSkyLightSources(LevelHeightAccessor height, ChunkSkyLightSources source) {
            super(height);
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) lowest[x + z * 16] = source.getLowestSourceY(x, z);
            }
            this.highest = source.getHighestLowestSourceY();
        }

        @Override public int getLowestSourceY(int x, int z) {
            return lowest[Objects.checkIndex(x, 16) + Objects.checkIndex(z, 16) * 16];
        }

        @Override public int getHighestLowestSourceY() { return highest; }
        @Override public void fillFrom(ChunkAccess chunk) {
            throw new UnsupportedOperationException("GENERATION_ENTITY_HANGING_SKY_SOURCE_SNAPSHOT_MUTATION");
        }
        @Override public boolean update(BlockGetter reader, int x, int y, int z) {
            throw new UnsupportedOperationException("GENERATION_ENTITY_HANGING_SKY_SOURCE_SNAPSHOT_MUTATION");
        }
    }

    /** Light queries retain native results while section arrays are returned as detached copies. */
    private static final class BoundedLightEngine extends LevelLightEngine {
        private final Placement placement;
        private final LevelLightEngine original;
        private final LayerLightEventListener block;
        private final LayerLightEventListener sky;

        BoundedLightEngine(Placement placement) {
            super(new LightChunkGetter() {
                @Override public LightChunk getChunkForLighting(int x, int z) {
                    throw readOnly(placement);
                }

                @Override public BlockGetter getLevel() { return placement.reader; }
            }, false, false);
            this.placement = placement;
            this.original = placement.access.getLightEngine();
            this.block = new BoundedLayer(LightLayer.BLOCK);
            this.sky = new BoundedLayer(LightLayer.SKY);
        }

        private static UnsupportedOperationException readOnly(Placement placement) {
            placement.requireScope();
            return new UnsupportedOperationException("GENERATION_ENTITY_HANGING_LIGHT_ENGINE_MUTATION");
        }

        private void requireSection(SectionPos section) {
            Objects.requireNonNull(section, "section");
            double minX = (double) section.x() * 16;
            double minZ = (double) section.z() * 16;
            placement.requireBounds(new AABB(minX, placement.reader.getMinBuildHeight(), minZ,
                    minX + 16, placement.reader.getMaxBuildHeight(), minZ + 16));
            // The native light store includes one padding section above and below the world.
            if (section.y() < original.getMinLightSection() || section.y() >= original.getMaxLightSection()) {
                throw new OutsideRegionException();
            }
        }

        @Override public LayerLightEventListener getLayerListener(LightLayer layer) {
            placement.requireScope();
            return switch (Objects.requireNonNull(layer, "layer")) {
                case BLOCK -> block;
                case SKY -> sky;
            };
        }

        @Override public int getRawBrightness(BlockPos position, int darken) {
            placement.requireBlock(position);
            return original.getRawBrightness(position, darken);
        }

        @Override public boolean lightOnInSection(SectionPos section) {
            requireSection(section);
            return original.lightOnInSection(section);
        }

        @Override public String getDebugData(LightLayer layer, SectionPos section) {
            requireSection(section);
            return original.getDebugData(Objects.requireNonNull(layer, "layer"), section);
        }

        @Override public LayerLightSectionStorage.SectionType getDebugSectionType(LightLayer layer, SectionPos section) {
            requireSection(section);
            return original.getDebugSectionType(Objects.requireNonNull(layer, "layer"), section);
        }

        @Override public boolean hasLightWork() {
            placement.requireScope();
            return original.hasLightWork();
        }

        @Override public int getLightSectionCount() {
            placement.requireScope();
            return original.getLightSectionCount();
        }

        @Override public int getMinLightSection() {
            placement.requireScope();
            return original.getMinLightSection();
        }

        @Override public int getMaxLightSection() {
            placement.requireScope();
            return original.getMaxLightSection();
        }

        @Override public void checkBlock(BlockPos position) { throw readOnly(placement); }
        @Override public int runLightUpdates() { throw readOnly(placement); }
        @Override public void updateSectionStatus(SectionPos section, boolean empty) { throw readOnly(placement); }
        @Override public void setLightEnabled(ChunkPos chunk, boolean enabled) { throw readOnly(placement); }
        @Override public void propagateLightSources(ChunkPos chunk) { throw readOnly(placement); }
        @Override public void queueSectionData(LightLayer layer, SectionPos section, DataLayer data) { throw readOnly(placement); }
        @Override public void retainData(ChunkPos chunk, boolean retain) { throw readOnly(placement); }

        private final class BoundedLayer implements LayerLightEventListener {
            private final LightLayer layer;

            BoundedLayer(LightLayer layer) { this.layer = layer; }

            @Override public DataLayer getDataLayerData(SectionPos section) {
                requireSection(section);
                DataLayer data = original.getLayerListener(layer).getDataLayerData(section);
                return data == null ? null : data.copy();
            }

            @Override public int getLightValue(BlockPos position) {
                placement.requireBlock(position);
                return original.getLayerListener(layer).getLightValue(position);
            }

            @Override public boolean hasLightWork() {
                placement.requireScope();
                return original.getLayerListener(layer).hasLightWork();
            }

            @Override public void checkBlock(BlockPos position) { throw readOnly(placement); }
            @Override public int runLightUpdates() { throw readOnly(placement); }
            @Override public void updateSectionStatus(SectionPos section, boolean empty) { throw readOnly(placement); }
            @Override public void setLightEnabled(ChunkPos chunk, boolean enabled) { throw readOnly(placement); }
            @Override public void propagateLightSources(ChunkPos chunk) { throw readOnly(placement); }
        }
    }
}
