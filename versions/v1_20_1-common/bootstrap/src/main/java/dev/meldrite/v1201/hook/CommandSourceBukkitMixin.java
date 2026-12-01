package dev.meldrite.v1201.hook;

import com.destroystokyo.paper.brigadier.BukkitBrigadierCommandSource;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.command.CraftEntityCommandSender;
import org.bukkit.craftbukkit.command.CraftBlockCommandSender;
import org.bukkit.craftbukkit.command.CraftRemoteConsoleCommandSender;
import org.bukkit.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CommandSourceStack.class)
public abstract class CommandSourceBukkitMixin implements BukkitBrigadierCommandSource {
    @Shadow @Final private CommandSource source;

    @Override public Entity getBukkitEntity() {
        var source = (CommandSourceStack) (Object) this;
        return source.getEntity() == null ? null : NativeEntityExtensions.bukkit(source.getEntity());
    }

    @Override public World getBukkitWorld() {
        var source = (CommandSourceStack) (Object) this;
        return source.getLevel() == null ? null : NativeEntityExtensions.world(source.getLevel());
    }

    @Override public Location getBukkitLocation() {
        var source = (CommandSourceStack) (Object) this;
        World world = getBukkitWorld();
        var position = source.getPosition();
        if (world == null || position == null) return null;
        var rotation = source.getRotation();
        return new Location(world, position.x, position.y, position.z,
                rotation == null ? 0 : rotation.y, rotation == null ? 0 : rotation.x);
    }

    @Override public CommandSender getBukkitSender() {
        var stack = (CommandSourceStack) (Object) this;
        // Preserve the output owner when an /execute command changes the source entity.
        if (source instanceof net.minecraft.world.entity.Entity entity) return NativeEntityExtensions.bukkit(entity);
        if (source instanceof MinecraftServer) return Bukkit.getConsoleSender();
        if (source instanceof net.minecraft.server.rcon.RconConsoleSource) return new CraftRemoteConsoleCommandSender(stack, source);
        if (source instanceof net.minecraft.world.level.BaseCommandBlock block) {
            var owner = block.createCommandSourceStack().getEntity();
            if (owner != null) return NativeEntityExtensions.bukkit(owner);
            if (source instanceof dev.meldrite.v1201.compat.NativeCommandBlockOutput access) {
                return new CraftBlockCommandSender(stack, access.meldrite$commandBlock(), source);
            }
        }
        // Mod-provided outputs still receive messages through their real native source.
        return new CraftEntityCommandSender(stack, source);
    }
}
