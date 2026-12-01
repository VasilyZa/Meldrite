package dev.meldrite.v1201.hook;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.level.dimension.end.DragonRespawnAnimation;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EndDragonFight.class)
public interface EnderDragonFightPaperAccessMixin {
    @Accessor("level") ServerLevel meldrite$world();
    @Accessor("dragonEvent") ServerBossEvent meldrite$bossBar();
    @Accessor("portalLocation") BlockPos meldrite$portalLocation();
    @Accessor("respawnStage") DragonRespawnAnimation meldrite$respawnState();
    @Accessor("respawnCrystals") List<EndCrystal> meldrite$respawnCrystals();
    @Accessor("gateways") it.unimi.dsi.fastutil.objects.ObjectArrayList<Integer> meldrite$gateways();
    @Invoker("findExitPortal") BlockPattern.BlockPatternMatch meldrite$findEndPortal();
    @Invoker("spawnExitPortal") void meldrite$generateEndPortal(boolean portals);
    @Invoker("setRespawnStage") void meldrite$setRespawnState(DragonRespawnAnimation state);
    @Invoker("respawnDragon") void meldrite$respawnDragon(List<EndCrystal> crystals);
    @Invoker("spawnNewGateway") void meldrite$generateNewEndGateway();
}
