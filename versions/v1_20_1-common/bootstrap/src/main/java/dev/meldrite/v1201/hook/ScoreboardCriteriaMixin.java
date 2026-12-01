package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeScoreboardBinding;
import java.util.function.Consumer;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Scoreboard.class)
abstract class ScoreboardCriteriaMixin {
    @Inject(method = "forAllObjectives(Lnet/minecraft/world/scores/criteria/ObjectiveCriteria;Ljava/lang/String;Ljava/util/function/Consumer;)V", at = @At("HEAD"))
    private void meldrite$customCriteria(ObjectiveCriteria criteria, String name, Consumer<Score> update, CallbackInfo callback) {
        NativeScoreboardBinding.updateCustomCriteria((Scoreboard) (Object) this, criteria, name, update);
    }
}
