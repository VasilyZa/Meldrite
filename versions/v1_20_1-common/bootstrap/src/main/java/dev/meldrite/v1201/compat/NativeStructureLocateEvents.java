package dev.meldrite.v1201.compat;

import com.mojang.datafixers.util.Pair;
import io.papermc.paper.event.world.StructuresLocateEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.bukkit.craftbukkit.util.CraftStructureSearchResult;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftLocation;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.util.StructureSearchResult;

/** Paper's pre-search event at the shared native structure-locate boundary. */
public final class NativeStructureLocateEvents {
    private NativeStructureLocateEvents() { }

    /** Dispatches for non-empty targets once Bukkit facades are ready. */
    public static StructuresLocateEvent fire(ServerLevel world, HolderSet<Structure> structures,
            BlockPos origin, int radius, boolean findUnexplored) {
        if (!NativeEntityExtensions.eventsAvailable() || structures.size() == 0) return null;
        var facade = NativeEntityExtensions.world(world);
        var registry = world.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var targets = new ArrayList<org.bukkit.generator.structure.Structure>(structures.size());
        for (var structure : structures) targets.add(bukkitStructure(registry, structure));
        // The deprecated configured-structure view also mutates this backing list.
        var event = new StructuresLocateEvent(facade, CraftLocation.toBukkit(origin, facade),
                targets, radius, findUnexplored);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return event;
    }

    public static HolderSet<Structure> nativeStructures(ServerLevel world,
            List<org.bukkit.generator.structure.Structure> structures) {
        var registry = world.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> targets = new ArrayList<>(structures.size());
        for (var structure : structures) targets.add(nativeStructure(registry, structure));
        return HolderSet.direct(targets);
    }

    public static Pair<BlockPos, Holder<Structure>> nativeResult(ServerLevel world,
            StructuresLocateEvent.Result result) {
        var registry = world.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var position = Objects.requireNonNull(result.pos(), "Structure result position");
        return Pair.of(new BlockPos(position.blockX(), position.blockY(), position.blockZ()),
                nativeStructure(registry, result.structure()));
    }

    public static StructureSearchResult bukkitResult(CraftWorld world, Pair<BlockPos, Holder<Structure>> result) {
        if (result == null) return null;
        var registry = world.getHandle().registryAccess().registryOrThrow(Registries.STRUCTURE);
        return new CraftStructureSearchResult(bukkitStructure(registry, result.getSecond()),
                CraftLocation.toBukkit(result.getFirst(), world));
    }

    private static org.bukkit.generator.structure.Structure bukkitStructure(Registry<Structure> registry,
            Holder<Structure> structure) {
        var id = registry.getResourceKey(structure.value())
                .orElseThrow(() -> new IllegalStateException("UNREGISTERED_NATIVE_STRUCTURE")).location();
        return Objects.requireNonNull(org.bukkit.Registry.STRUCTURE.get(CraftNamespacedKey.fromMinecraft(id)),
                "UNPROJECTED_NATIVE_STRUCTURE: " + id);
    }

    private static Holder<Structure> nativeStructure(Registry<Structure> registry,
            org.bukkit.generator.structure.Structure structure) {
        var id = CraftNamespacedKey.toMinecraft(Objects.requireNonNull(structure, "structure").getKey());
        return registry.getHolder(ResourceKey.create(Registries.STRUCTURE, id))
                .orElseThrow(() -> new IllegalArgumentException("Unknown native structure: " + id));
    }
}
