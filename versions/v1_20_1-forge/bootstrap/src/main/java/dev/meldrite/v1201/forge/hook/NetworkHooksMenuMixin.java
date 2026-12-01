package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.ForgeMenuEvents;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraftforge.network.NetworkHooks;
import org.spongepowered.asm.mixin.Mixin;

/** Keeps Forge's custom opening packet and container events around the Bukkit menu gate. */
@Mixin(value = NetworkHooks.class, remap = false)
public abstract class NetworkHooksMenuMixin {
    @WrapMethod(method = "openScreen(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)V")
    private static void meldrite$openScreen(ServerPlayer player, MenuProvider provider,
            Consumer<FriendlyByteBuf> extraData, Operation<Void> original) {
        ForgeMenuEvents.openScreen(player, provider, guarded -> original.call(player, guarded, extraData));
    }
}
