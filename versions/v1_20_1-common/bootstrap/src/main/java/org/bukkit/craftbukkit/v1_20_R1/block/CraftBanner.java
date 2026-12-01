package org.bukkit.craftbukkit.v1_20_R1.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.meldrite.v1201.compat.NativeBlockData;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;

public final class CraftBanner extends CraftNameableBlockEntityState<BannerBlockEntity> implements Banner {
    public CraftBanner(ServerLevel world, BlockPos position, BlockState state, BannerBlockEntity tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    @Override protected void setNativeCustomName(Component name) { snapshot.setCustomName(name); }
    @Override protected void setLiveCustomName(BannerBlockEntity tile, Component name) { tile.setCustomName(name); }
    @Override public DyeColor getBaseColor() { return DyeColor.valueOf(snapshot.getBaseColor().name()); }
    @Override public void setBaseColor(DyeColor color) {
        Objects.requireNonNull(color, "color");
        String suffix = getType().name().endsWith("_WALL_BANNER") ? "_WALL_BANNER" : "_BANNER";
        state = NativeBlockData.block(Material.valueOf(color.name() + suffix)).withPropertiesOf(state);
        snapshot.baseColor = net.minecraft.world.item.DyeColor.valueOf(color.name());
        snapshot.patterns = null;
    }

    @Override public List<Pattern> getPatterns() {
        ListTag tags = snapshot.saveWithoutMetadata().getList("Patterns", Tag.TAG_COMPOUND);
        List<Pattern> result = new ArrayList<>(tags.size());
        for (int index = 0; index < tags.size(); index++) {
            CompoundTag tag = tags.getCompound(index);
            PatternType type = PatternType.getByIdentifier(tag.getString("Pattern"));
            if (type == null) throw new UnsupportedOperationException("Unmapped native banner pattern: " + tag.getString("Pattern"));
            result.add(new Pattern(DyeColor.getByWoolData((byte) tag.getInt("Color")), type));
        }
        return result;
    }

    @Override public void setPatterns(List<Pattern> patterns) {
        ListTag tags = new ListTag();
        for (Pattern pattern : Objects.requireNonNull(patterns, "patterns")) {
            Objects.requireNonNull(pattern, "pattern");
            CompoundTag tag = new CompoundTag();
            tag.putInt("Color", pattern.getColor().getWoolData());
            tag.putString("Pattern", pattern.getPattern().getIdentifier());
            tags.add(tag);
        }
        CompoundTag nbt = snapshot.saveWithoutMetadata();
        nbt.put("Patterns", tags);
        snapshot.load(nbt);
    }

    @Override public void addPattern(Pattern pattern) { List<Pattern> patterns = getPatterns(); patterns.add(pattern); setPatterns(patterns); }
    @Override public Pattern getPattern(int index) { return getPatterns().get(index); }
    @Override public Pattern removePattern(int index) { List<Pattern> patterns = getPatterns(); Pattern removed = patterns.remove(index); setPatterns(patterns); return removed; }
    @Override public void setPattern(int index, Pattern pattern) { List<Pattern> patterns = getPatterns(); patterns.set(index, pattern); setPatterns(patterns); }
    @Override public int numberOfPatterns() { return snapshot.saveWithoutMetadata().getList("Patterns", Tag.TAG_COMPOUND).size(); }
}
