package org.bukkit.craftbukkit.v1_20_R1.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;

/** Captures native block writes and applies them as a single generation batch. */
public final class BlockStateListPopulator implements WorldGenLevel {
    private final WorldGenLevel world;
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private final Map<BlockPos, BlockEntity> entities = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> flags = new LinkedHashMap<>();
    public BlockStateListPopulator(WorldGenLevel world) { this.world = java.util.Objects.requireNonNull(world, "world"); }
    public BlockState getBlockState(BlockPos pos) { return blocks.containsKey(pos) ? blocks.get(pos) : world.getBlockState(pos); }
    public BlockEntity getBlockEntity(BlockPos pos) { return entities.containsKey(pos) ? entities.get(pos) : world.getBlockEntity(pos); }
    public boolean setBlock(BlockPos pos, BlockState state, int flags) {
        BlockPos immutable = pos.immutable();
        blocks.put(immutable, state);
        this.flags.put(immutable, flags);
        entities.put(immutable, state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock provider ? provider.newBlockEntity(immutable, state) : null);
        return true;
    }
    public List<CraftBlockState> getList() {
        List<CraftBlockState> result = new ArrayList<>();
        for (var entry : blocks.entrySet()) {
            var snapshot = world instanceof net.minecraft.server.level.ServerLevel serverWorld
                    ? CraftBlockState.createCaptured(serverWorld, entry.getKey(), entry.getValue(), entities.get(entry.getKey()))
                    : CraftBlockState.createUnplaced(entry.getValue(), entities.get(entry.getKey()));
            ((CraftBlockState) snapshot).setFlag(flags.get(entry.getKey()));
            result.add((CraftBlockState) snapshot);
        }
        return result;
    }
    public void updateList() { for (var entry : blocks.entrySet()) world.setBlock(entry.getKey(), entry.getValue(), flags.get(entry.getKey())); }
    public void refreshTiles() { }
    public Map<BlockPos, BlockState> getBlocks() { return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(blocks)); }
    public WorldGenLevel getWorld() { return world; }
    @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public boolean isStateAtPosition(BlockPos pos, java.util.function.Predicate<BlockState> predicate) { return predicate.test(getBlockState(pos)); }
    @Override public boolean isFluidAtPosition(BlockPos pos, java.util.function.Predicate<net.minecraft.world.level.material.FluidState> predicate) { return predicate.test(getFluidState(pos)); }
    @Override public boolean setBlock(BlockPos pos, BlockState state, int flags, int depth) { return setBlock(pos, state, flags); }
    @Override public boolean removeBlock(BlockPos pos, boolean moved) { return setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3); }
    @Override public boolean destroyBlock(BlockPos pos, boolean drop, net.minecraft.world.entity.Entity source, int depth) {
        return !getBlockState(pos).isAir() && setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
    }
    @Override public boolean addFreshEntity(net.minecraft.world.entity.Entity entity) { return world.addFreshEntity(entity); }
    @Override public int getMinBuildHeight() { return world.getMinBuildHeight(); }
    @Override public int getHeight() { return world.getHeight(); }
    @Override public net.minecraft.world.level.BlockGetter getChunkForCollisions(int x, int z) { return world.getChunkForCollisions(x, z); }
    @Override public int getBlockTint(BlockPos pos, net.minecraft.world.level.ColorResolver resolver) { return world.getBlockTint(pos, resolver); }
    @Override public long getSeed() { return world.getSeed(); }
    @Override public net.minecraft.server.level.ServerLevel getLevel() { return world.getLevel(); }
    @Override public net.minecraft.world.level.storage.LevelData getLevelData() { return world.getLevelData(); }
    @Override public long nextSubTickCount() { return world.nextSubTickCount(); }
    @Override public net.minecraft.world.ticks.LevelTickAccess<net.minecraft.world.level.block.Block> getBlockTicks() { return world.getBlockTicks(); }
    @Override public net.minecraft.world.ticks.LevelTickAccess<net.minecraft.world.level.material.Fluid> getFluidTicks() { return world.getFluidTicks(); }
    @Override public net.minecraft.world.DifficultyInstance getCurrentDifficultyAt(net.minecraft.core.BlockPos p0) { return world.getCurrentDifficultyAt(p0); }
    @Override public net.minecraft.server.MinecraftServer getServer() { return world.getServer(); }
    @Override public net.minecraft.world.level.chunk.ChunkSource getChunkSource() { return world.getChunkSource(); }
    @Override public net.minecraft.util.RandomSource getRandom() { return world.getRandom(); }
    @Override public void playSound(net.minecraft.world.entity.player.Player p0, net.minecraft.core.BlockPos p1, net.minecraft.sounds.SoundEvent p2, net.minecraft.sounds.SoundSource p3, float p4, float p5) { world.playSound(p0, p1, p2, p3, p4, p5); }
    @Override public void addParticle(net.minecraft.core.particles.ParticleOptions p0, double p1, double p2, double p3, double p4, double p5, double p6) { world.addParticle(p0, p1, p2, p3, p4, p5, p6); }
    @Override public void levelEvent(net.minecraft.world.entity.player.Player p0, int p1, net.minecraft.core.BlockPos p2, int p3) { world.levelEvent(p0, p1, p2, p3); }
    @Override public void gameEvent(net.minecraft.world.level.gameevent.GameEvent p0, net.minecraft.world.phys.Vec3 p1, net.minecraft.world.level.gameevent.GameEvent.Context p2) { world.gameEvent(p0, p1, p2); }
    @Override public java.util.List<? extends net.minecraft.world.entity.player.Player> players() { return world.players(); }
    @Override public java.util.List<net.minecraft.world.entity.Entity> getEntities(net.minecraft.world.entity.Entity p0, net.minecraft.world.phys.AABB p1, java.util.function.Predicate<? super net.minecraft.world.entity.Entity> p2) { return world.getEntities(p0, p1, p2); }
    @Override public <T extends net.minecraft.world.entity.Entity> java.util.List<T> getEntities(net.minecraft.world.level.entity.EntityTypeTest<net.minecraft.world.entity.Entity, T> p0, net.minecraft.world.phys.AABB p1, java.util.function.Predicate<? super T> p2) { return world.getEntities(p0, p1, p2); }
    @Override public net.minecraft.world.level.chunk.ChunkAccess getChunk(int p0, int p1, net.minecraft.world.level.chunk.ChunkStatus p2, boolean p3) { return world.getChunk(p0, p1, p2, p3); }
    @Override public int getHeight(net.minecraft.world.level.levelgen.Heightmap.Types p0, int p1, int p2) { return world.getHeight(p0, p1, p2); }
    @Override public int getSkyDarken() { return world.getSkyDarken(); }
    @Override public net.minecraft.world.level.biome.BiomeManager getBiomeManager() { return world.getBiomeManager(); }
    @Override public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getUncachedNoiseBiome(int p0, int p1, int p2) { return world.getUncachedNoiseBiome(p0, p1, p2); }
    @Override public boolean isClientSide() { return world.isClientSide(); }
    @Override public int getSeaLevel() { return world.getSeaLevel(); }
    @Override public net.minecraft.world.level.dimension.DimensionType dimensionType() { return world.dimensionType(); }
    @Override public net.minecraft.core.RegistryAccess registryAccess() { return world.registryAccess(); }
    @Override public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() { return world.enabledFeatures(); }
    @Override public float getShade(net.minecraft.core.Direction p0, boolean p1) { return world.getShade(p0, p1); }
    @Override public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() { return world.getLightEngine(); }
    @Override public net.minecraft.world.level.border.WorldBorder getWorldBorder() { return world.getWorldBorder(); }
}
