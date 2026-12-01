package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeAnimalBreeding;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.animal.Fox$FoxBreedGoal")
public abstract class AnimalFoxBreedEventsMixin extends BreedGoal {
    protected AnimalFoxBreedEventsMixin(Animal animal, double speed) {
        super(animal, speed);
    }

    @WrapMethod(method = "breed", require = 1)
    private void meldrite$breeding(Operation<Void> original) {
        NativeAnimalBreeding.breed(animal, partner, (ServerLevel) level, () -> original.call());
    }

    @Inject(method = "breed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/Animal;getLoveCause()Lnet/minecraft/server/level/ServerPlayer;",
            ordinal = 0), cancellable = true, require = 1)
    private void meldrite$beforeParentsCommit(CallbackInfo ci, @Local Fox child) {
        // Forge has already applied BabyEntitySpawnEvent's replacement/cancellation at this point.
        if (!NativeEntityExtensions.eventsAvailable()) return;
        if (!NativeAnimalBreeding.canPrepare(animal, partner, (ServerLevel) level, child)) {
            ci.cancel();
            return;
        }
        child.setAge(-24000);
        child.moveTo(animal.getX(), animal.getY(), animal.getZ(), 0.0F, 0.0F);
        if (!NativeAnimalBreeding.approve(animal, partner, (ServerLevel) level, child)) ci.cancel();
    }

    @WrapOperation(method = "breed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/Fox;setAge(I)V"), require = 1)
    private void meldrite$preserveChildAge(Fox child, int age, Operation<Void> original) {
        // Initialization precedes the event so the native continuation retains plugin edits.
        if (!NativeAnimalBreeding.childInitialized(animal, child)) original.call(child, age);
    }

    @WrapOperation(method = "breed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/Fox;moveTo(DDDFF)V"), require = 1)
    private void meldrite$preserveChildPosition(Fox child, double x, double y, double z, float yaw, float pitch,
            Operation<Void> original) {
        if (!NativeAnimalBreeding.childInitialized(animal, child)) original.call(child, x, y, z, yaw, pitch);
    }

    @WrapOperation(method = "breed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V"), require = 1)
    private void meldrite$addChild(ServerLevel world, Entity child, Operation<Void> original) {
        NativeAnimalBreeding.addChild(animal, child, () -> original.call(world, child));
    }

    @WrapOperation(method = "breed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"), require = 1)
    private int meldrite$experience(RandomSource random, int bound, Operation<Integer> original) {
        return NativeAnimalBreeding.experienceRoll(animal, () -> original.call(random, bound));
    }

    @WrapOperation(method = "breed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean meldrite$addExperience(Level world, Entity entity, Operation<Boolean> original) {
        return NativeAnimalBreeding.addExperience(animal, entity, () -> original.call(world, entity));
    }
}
