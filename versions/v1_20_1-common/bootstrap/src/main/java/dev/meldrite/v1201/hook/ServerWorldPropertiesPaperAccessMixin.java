package dev.meldrite.v1201.hook;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ServerLevel.class)
public interface ServerWorldPropertiesPaperAccessMixin { @Accessor("serverLevelData") ServerLevelData meldrite$properties(); }
