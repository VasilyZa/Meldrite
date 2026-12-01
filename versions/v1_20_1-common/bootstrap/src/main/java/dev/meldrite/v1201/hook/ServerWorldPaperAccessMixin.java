package dev.meldrite.v1201.hook;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(ServerLevel.class)
public interface ServerWorldPaperAccessMixin {
    @Invoker("getEntities") LevelEntityGetter<Entity> meldrite$entityLookup();
    @Accessor("entityManager") PersistentEntitySectionManager<Entity> meldrite$entityManager();
    @Invoker("findLightningRod") java.util.Optional<net.minecraft.core.BlockPos> meldrite$findLightningRod(net.minecraft.core.BlockPos position);
}
