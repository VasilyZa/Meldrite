package dev.meldrite.v1201.hook;

import java.util.Map;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Raids.class)
public interface RaidManagerPaperAccessMixin {
    @Accessor("raidMap") Map<Integer, Raid> meldrite$raids();
}
