package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntityInteractionPlatform;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ForgeHooks.class, remap = false)
public abstract class EntityInteractionEventsMixin {
    @WrapMethod(method = "onInteractEntity", remap = false, require = 1)
    private static InteractionResult meldrite$entity(Player player, Entity entity, InteractionHand hand,
            Operation<InteractionResult> original) {
        return NativeEntityInteractionPlatform.resolve(player, entity, hand, null, original.call(player, entity, hand));
    }

    @WrapMethod(method = "onInteractEntityAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            remap = false, require = 1)
    private static InteractionResult meldrite$entityAt(Player player, Entity entity, Vec3 position, InteractionHand hand,
            Operation<InteractionResult> original) {
        return NativeEntityInteractionPlatform.resolve(player, entity, hand, position, original.call(player, entity, position, hand));
    }
}
