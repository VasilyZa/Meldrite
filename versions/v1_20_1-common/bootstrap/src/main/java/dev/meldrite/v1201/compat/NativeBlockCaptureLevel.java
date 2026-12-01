package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.ScheduledTick;

/** A private write view for a single native block operation awaiting an event decision. */
final class NativeBlockCaptureLevel implements LevelAccessor {
    @FunctionalInterface
    interface Setter {
        boolean set(BlockState state, int flags);
    }

    interface Capture {
        ServerLevel world();
        void open();
        BlockState state(BlockPos pos);
        FluidState fluid(BlockPos pos);
        BlockEntity entity(BlockPos pos);
        boolean write(BlockPos pos, BlockState state, int flags, Setter setter);
        boolean remove(BlockPos pos, boolean moving, BlockState state, int flags);
        boolean destroy(BlockPos pos, boolean drop, Entity source, int depth, BlockState state, int flags);
        void defer(Runnable effect);
    }

    private final Capture scope;
    private final CapturedTicks<Block> blockTicks;
    private final CapturedTicks<Fluid> fluidTicks;
    private long subTickOrder;

    NativeBlockCaptureLevel(Capture scope) {
        this.scope = scope;
        blockTicks = new CapturedTicks<>(scope.world().getBlockTicks());
        fluidTicks = new CapturedTicks<>(scope.world().getFluidTicks());
    }

    private ServerLevel world() {
        scope.open();
        return scope.world();
    }

    @Override
    public BlockState getBlockState(BlockPos pos) { return scope.state(pos); }

    @Override
    public FluidState getFluidState(BlockPos pos) { return scope.fluid(pos); }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) { return scope.entity(pos); }

    @Override
    public boolean isStateAtPosition(BlockPos pos, Predicate<BlockState> predicate) {
        return predicate.test(getBlockState(pos));
    }

    @Override
    public boolean isFluidAtPosition(BlockPos pos, Predicate<FluidState> predicate) {
        return predicate.test(getFluidState(pos));
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int depth) {
        BlockPos target = pos.immutable();
        return scope.write(target, state, flags, (accepted, acceptedFlags) ->
                world().setBlock(target, accepted, acceptedFlags, depth));
    }

    @Override
    public boolean removeBlock(BlockPos pos, boolean moving) {
        BlockState replacement = getFluidState(pos).createLegacyBlock();
        BlockPos target = pos.immutable();
        int flags = 3 | (moving ? 64 : 0);
        return scope.write(target, replacement, flags, (accepted, acceptedFlags) ->
                scope.remove(target, moving, accepted, acceptedFlags));
    }

    @Override
    public boolean destroyBlock(BlockPos pos, boolean drop, Entity source, int depth) {
        if (getBlockState(pos).isAir()) return false;
        BlockState replacement = getFluidState(pos).createLegacyBlock();
        BlockPos target = pos.immutable();
        return scope.write(target, replacement, 3, (accepted, flags) ->
                scope.destroy(target, drop, source, depth, accepted, flags));
    }

    @Override
    public boolean addFreshEntity(Entity entity) {
        scope.defer(() -> world().addFreshEntity(entity));
        return true;
    }

    @Override
    public void blockUpdated(BlockPos pos, Block block) {
        BlockPos target = pos.immutable();
        scope.defer(() -> world().blockUpdated(target, block));
    }

    @Override
    public void neighborShapeChanged(Direction direction, BlockState state, BlockPos pos, BlockPos neighbor,
            int flags, int depth) {
        BlockPos target = pos.immutable();
        BlockPos adjacent = neighbor.immutable();
        scope.defer(() -> world().neighborShapeChanged(direction, state, target, adjacent, flags, depth));
    }

    @Override
    public void playSound(Player player, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch) {
        BlockPos target = pos.immutable();
        scope.defer(() -> world().playSound(player, target, sound, source, volume, pitch));
    }

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        scope.defer(() -> world().addParticle(particle, x, y, z, dx, dy, dz));
    }

    @Override
    public void levelEvent(Player player, int event, BlockPos pos, int data) {
        BlockPos target = pos.immutable();
        scope.defer(() -> world().levelEvent(player, event, target, data));
    }

    @Override
    public void gameEvent(GameEvent event, Vec3 pos, GameEvent.Context context) {
        scope.defer(() -> world().gameEvent(event, pos, context));
    }

    @Override
    public long nextSubTickCount() {
        scope.open();
        return subTickOrder++;
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        scope.open();
        return blockTicks;
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        scope.open();
        return fluidTicks;
    }

    private final class CapturedTicks<T> implements LevelTickAccess<T> {
        private final LevelTickAccess<T> nativeTicks;
        private final List<ScheduledTick<T>> pending = new ArrayList<>();

        private CapturedTicks(LevelTickAccess<T> nativeTicks) { this.nativeTicks = nativeTicks; }

        private boolean pending(BlockPos pos, T type) {
            for (ScheduledTick<T> tick : pending) {
                if (tick.type() == type && tick.pos().equals(pos)) return true;
            }
            return false;
        }

        @Override
        public void schedule(ScheduledTick<T> tick) {
            scope.open();
            ScheduledTick<T> captured = new ScheduledTick<>(tick.type(), tick.pos().immutable(), tick.triggerTick(),
                    tick.priority(), tick.subTickOrder());
            if (!nativeTicks.hasScheduledTick(tick.pos(), tick.type()) && !pending(tick.pos(), tick.type())) {
                pending.add(captured);
            }
            scope.defer(() -> nativeTicks.schedule(new ScheduledTick<>(captured.type(), captured.pos(),
                    captured.triggerTick(), captured.priority(), world().nextSubTickCount())));
        }

        @Override
        public boolean hasScheduledTick(BlockPos pos, T type) {
            scope.open();
            return pending(pos, type) || nativeTicks.hasScheduledTick(pos, type);
        }

        @Override
        public int count() {
            scope.open();
            return nativeTicks.count() + pending.size();
        }

        @Override
        public boolean willTickThisTick(BlockPos pos, T type) {
            scope.open();
            return nativeTicks.willTickThisTick(pos, type);
        }
    }

    @Override
    public LevelData getLevelData() { return world().getLevelData(); }

    @Override
    public DifficultyInstance getCurrentDifficultyAt(BlockPos pos) { return world().getCurrentDifficultyAt(pos); }

    @Override
    public MinecraftServer getServer() { return world().getServer(); }

    @Override
    public ChunkSource getChunkSource() { return world().getChunkSource(); }

    @Override
    public RandomSource getRandom() { return world().getRandom(); }

    @Override
    public List<? extends Player> players() { return world().players(); }

    @Override
    public List<Entity> getEntities(Entity excluded, AABB box, Predicate<? super Entity> predicate) {
        return world().getEntities(excluded, box, predicate);
    }

    @Override
    public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> type, AABB box, Predicate<? super T> predicate) {
        return world().getEntities(type, box, predicate);
    }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean create) {
        return world().getChunk(x, z, status, create);
    }

    @Override
    public boolean hasChunk(int x, int z) { return world().hasChunk(x, z); }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) { return world().getHeight(type, x, z); }

    @Override
    public int getSkyDarken() { return world().getSkyDarken(); }

    @Override
    public BiomeManager getBiomeManager() { return world().getBiomeManager(); }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) { return world().getUncachedNoiseBiome(x, y, z); }

    @Override
    public boolean isClientSide() { return world().isClientSide(); }

    @Override
    public int getSeaLevel() { return world().getSeaLevel(); }

    @Override
    public DimensionType dimensionType() { return world().dimensionType(); }

    @Override
    public RegistryAccess registryAccess() { return world().registryAccess(); }

    @Override
    public FeatureFlagSet enabledFeatures() { return world().enabledFeatures(); }

    @Override
    public float getShade(Direction direction, boolean shade) { return world().getShade(direction, shade); }

    @Override
    public LevelLightEngine getLightEngine() { return world().getLightEngine(); }

    @Override
    public WorldBorder getWorldBorder() { return world().getWorldBorder(); }

    @Override
    public BlockGetter getChunkForCollisions(int x, int z) { return world().getChunkForCollisions(x, z); }
}
