package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.tree.CommandNode;
import dev.meldrite.v1201.compat.NativeCommandTreeEvents;
import net.minecraftforge.server.command.CommandHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge builds the client tree through CommandHelper instead of the vanilla copier. */
@Mixin(value = CommandHelper.class, remap = false)
public abstract class CommandTreeMergeMixin {
    @WrapOperation(method = "mergeCommandNode", at = @At(value = "INVOKE",
            target = "Lcom/mojang/brigadier/tree/CommandNode;canUse(Ljava/lang/Object;)Z"), require = 1)
    private static boolean meldrite$visibleNode(CommandNode<?> node, Object source, Operation<Boolean> original) {
        return NativeCommandTreeEvents.isNameVisible(node.getName()) && original.call(node, source);
    }
}
