package dev.meldrite.v1201.compat;

/** Native CraftBukkit-compatible beehive capacity state. */
public interface NativeBeehiveCapacity {
    int meldrite$getMaxBees();
    void meldrite$setMaxBees(int maxBees);
    java.util.List<net.minecraft.world.entity.Entity> meldrite$releaseBees(net.minecraft.server.level.ServerLevel world,
            net.minecraft.world.level.block.state.BlockState state, boolean force);
}
