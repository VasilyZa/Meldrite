package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.datafixers.util.Pair;
import dev.meldrite.v1201.compat.NativeStructureLocateEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorStructureLocateMixin {
    @Inject(method = "findNearestMapStructure(Lnet/minecraft/server/level/ServerLevel;"
            + "Lnet/minecraft/core/HolderSet;Lnet/minecraft/core/BlockPos;IZ)Lcom/mojang/datafixers/util/Pair;",
            at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void meldrite$locateStructures(ServerLevel world, HolderSet<Structure> structures, BlockPos origin,
            int radius, boolean findUnexplored, CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> callback,
            @Local(argsOnly = true, index = 2) LocalRef<HolderSet<Structure>> targets,
            @Local(argsOnly = true, index = 3) LocalRef<BlockPos> center,
            @Local(argsOnly = true, index = 4) LocalIntRef searchRadius,
            @Local(argsOnly = true, index = 5) LocalBooleanRef unexplored) {
        var event = NativeStructureLocateEvents.fire(world, structures, origin, radius, findUnexplored);
        if (event == null) return;
        if (event.isCancelled()) {
            callback.setReturnValue(null);
            return;
        }
        var replacement = event.getResult();
        if (replacement != null) {
            callback.setReturnValue(NativeStructureLocateEvents.nativeResult(world, replacement));
            return;
        }
        // Continue the native method, including Loader hooks, with the plugin's arguments.
        targets.set(NativeStructureLocateEvents.nativeStructures(world, event.getStructures()));
        center.set(CraftLocation.toBlockPosition(event.getOrigin()));
        searchRadius.set(event.getRadius());
        unexplored.set(event.shouldFindUnexplored());
    }
}
