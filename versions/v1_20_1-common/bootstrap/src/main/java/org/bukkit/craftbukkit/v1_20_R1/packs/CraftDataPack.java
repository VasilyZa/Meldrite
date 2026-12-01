package org.bukkit.craftbukkit.v1_20_R1.packs;

import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlags;
import org.bukkit.Bukkit;
import org.bukkit.FeatureFlag;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.v1_20_R1.CraftFeatureFlag;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;

@SuppressWarnings("removal")
public class CraftDataPack implements org.bukkit.packs.DataPack {
    private final Pack handle;
    public CraftDataPack(Pack handle) { this.handle = java.util.Objects.requireNonNull(handle); }
    public Pack getHandle() { return handle; }
    public String getRawId() { return handle.getId(); }
    @Override public NamespacedKey getKey() { return NamespacedKey.fromString(getRawId()); }
    @Override public String getTitle() { return CraftChatMessage.fromComponent(handle.getTitle()); }
    @Override public String getDescription() { return CraftChatMessage.fromComponent(handle.getDescription()); }
    @Override public int getPackFormat() {
        try (var pack = handle.open()) {
            var metadata = pack.getMetadataSection(PackMetadataSection.TYPE);
            return metadata == null ? 0 : metadata.getPackFormat();
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read datapack metadata: " + getRawId(), failure); }
    }
    @Override public boolean isEnabled() { return ((CraftServer) Bukkit.getServer()).getServer().getPackRepository().getSelectedIds().contains(getRawId()); }
    @Override public boolean isRequired() { return handle.isRequired(); }
    @Override public Compatibility getCompatibility() { return switch (handle.getCompatibility()) { case COMPATIBLE -> Compatibility.COMPATIBLE; case TOO_NEW -> Compatibility.NEW; case TOO_OLD -> Compatibility.OLD; }; }
    @Override public Set<FeatureFlag> getRequestedFeatures() {
        return FeatureFlags.REGISTRY.toNames(handle.getRequestedFeatures()).stream()
                .map(id -> (FeatureFlag) CraftFeatureFlag.getFromNMS(CraftNamespacedKey.fromMinecraft(id))).collect(Collectors.toUnmodifiableSet());
    }
    @Override public Source getSource() {
        var source = handle.getPackSource();
        if (source == PackSource.BUILT_IN) return Source.BUILT_IN;
        if (source == PackSource.FEATURE) return Source.FEATURE;
        if (source == PackSource.WORLD) return Source.WORLD;
        if (source == PackSource.SERVER) return Source.SERVER;
        return Source.DEFAULT;
    }
}
