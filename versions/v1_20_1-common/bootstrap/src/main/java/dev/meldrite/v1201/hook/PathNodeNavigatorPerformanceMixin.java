package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.perf.PathSearchBatch;
import dev.meldrite.v1201.perf.PerformanceSettings;
import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.Target;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PathFinder.class, priority = 900)
public abstract class PathNodeNavigatorPerformanceMixin {
    @Shadow @Final private NodeEvaluator nodeEvaluator;
    @WrapMethod(method = "findPath(Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/world/level/pathfinder/Node;Ljava/util/Map;FIF)Lnet/minecraft/world/level/pathfinder/Path;")
    private Path meldrite$indexTargets(ProfilerFiller profiler, Node start, Map<Target, BlockPos> targets,
                                      float followRange, int distance, float rangeMultiplier, Operation<Path> original) {
        Class<?> evaluator = nodeEvaluator.getClass();
        boolean vanilla = evaluator == net.minecraft.world.level.pathfinder.WalkNodeEvaluator.class
                || evaluator == net.minecraft.world.level.pathfinder.FlyNodeEvaluator.class
                || evaluator == net.minecraft.world.level.pathfinder.SwimNodeEvaluator.class
                || evaluator == net.minecraft.world.level.pathfinder.AmphibiousNodeEvaluator.class;
        return PathSearchBatch.run(this, targets, vanilla,
                () -> original.call(profiler, start, targets, followRange, distance, rangeMultiplier));
    }
    @WrapMethod(method = "getBestH")
    private float meldrite$nearestTarget(Node node, Set<Target> targets, Operation<Float> original) {
        Float result = PathSearchBatch.calculate(this, node);
        return result == null ? original.call(node, targets) : result;
    }
    @Inject(method = "findPath(Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/world/level/pathfinder/Node;Ljava/util/Map;FIF)Lnet/minecraft/world/level/pathfinder/Path;",
            at = @At(value = "INVOKE", target = "Ljava/util/Set;stream()Ljava/util/stream/Stream;"))
    private void meldrite$finishTargetDistances(ProfilerFiller profiler, Node start, Map<Target, BlockPos> targets,
                                               float followRange, int distance, float rangeMultiplier,
                                               CallbackInfoReturnable<Path> cir) {
        PathSearchBatch.finish(this);
    }
    @WrapOperation(method = "reconstructPath", at = @At(value = "INVOKE",
            target = "Ljava/util/List;add(ILjava/lang/Object;)V"), require = 0)
    private void meldrite$appendPathNode(List<Node> nodes, int index, Object node, Operation<Void> original) {
        original.call(nodes, PerformanceSettings.PATH_INDEX ? nodes.size() : index, node);
    }
    @WrapOperation(method = "reconstructPath", at = @At(value = "NEW", target = "net/minecraft/world/level/pathfinder/Path"), require = 0)
    private Path meldrite$reversePath(List<Node> nodes, BlockPos target, boolean reached, Operation<Path> original) {
        if (PerformanceSettings.PATH_INDEX) Collections.reverse(nodes);
        return original.call(nodes, target, reached);
    }
}
