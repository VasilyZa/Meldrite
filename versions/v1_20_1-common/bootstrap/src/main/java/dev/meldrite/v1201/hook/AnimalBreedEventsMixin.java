package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeAnimalBreeding;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Animal.class)
public abstract class AnimalBreedEventsMixin {
    @WrapMethod(method = "spawnChildFromBreeding", require = 1)
    private void meldrite$breeding(ServerLevel world, Animal partner, Operation<Void> original) {
        NativeAnimalBreeding.breed((Animal) (Object) this, partner, world, () -> original.call(world, partner));
    }

    @Inject(method = "spawnChildFromBreeding", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/AgeableMob;setBaby(Z)V"), cancellable = true, require = 1)
    private void meldrite$validateChild(ServerLevel world, Animal partner, CallbackInfo ci, @Local AgeableMob child) {
        if (!NativeAnimalBreeding.canPrepare((Animal) (Object) this, partner, world, child)) ci.cancel();
    }

    @WrapMethod(method = "finalizeSpawnChildFromBreeding", require = 1)
    private void meldrite$finishBreeding(ServerLevel world, Animal partner, AgeableMob child, Operation<Void> original) {
        NativeAnimalBreeding.finish((Animal) (Object) this, partner, world, child,
                () -> original.call(world, partner, child));
    }

    @WrapOperation(method = "spawnChildFromBreeding", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V"), require = 1)
    private void meldrite$addChild(ServerLevel world, Entity child, Operation<Void> original) {
        // Cancelling only finalizeSpawnChildFromBreeding would still admit the child here.
        NativeAnimalBreeding.addChild((Animal) (Object) this, child, () -> original.call(world, child));
    }

    @WrapOperation(method = "finalizeSpawnChildFromBreeding", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"), require = 1)
    private int meldrite$experience(RandomSource random, int bound, Operation<Integer> original) {
        return NativeAnimalBreeding.experienceRoll((Animal) (Object) this, () -> original.call(random, bound));
    }

    @WrapOperation(method = "finalizeSpawnChildFromBreeding", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean meldrite$addExperience(ServerLevel world, Entity entity, Operation<Boolean> original) {
        return NativeAnimalBreeding.addExperience((Animal) (Object) this, entity, () -> original.call(world, entity));
    }
}
