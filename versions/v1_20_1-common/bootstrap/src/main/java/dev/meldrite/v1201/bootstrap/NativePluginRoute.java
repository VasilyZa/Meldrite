package dev.meldrite.v1201.bootstrap;

import dev.meldrite.paper.compat.LegacyMappings;
import dev.meldrite.plugin.spi.NativeRoute;
import java.util.Set;
import java.util.function.Function;

/** Shared CraftBukkit and legacy native exports, resolved by the owning Target. */
public final class NativePluginRoute {
    private NativePluginRoute() {}

    public static NativeRoute create(ClassLoader runtime, LegacyMappings.RuntimeNamespace mappings,
                                     Function<String, String> fallback) {
        return new NativeRoute(runtime, Set.of(), Set.of("META-INF/mappings/reobf.tiny"), requestedName -> {
            // Reflection callers commonly pass JVM internal names even though
            // Class.forName expects dotted names. Normalize before routing.
            String name = requestedName.replace('/', '.');
            // The transform and reflection boundary have already selected the
            // Target namespace. Ambiguous Mojang names must reach that class
            // before legacy aliases are considered.
            String internalName = name.replace('.', '/');
            if (name.startsWith("net.minecraft.")
                    && !mappings.intermediaryClassName(internalName).equals(internalName)) {
                try { runtime.loadClass(name); return name; }
                catch (ClassNotFoundException ignored) { return null; }
            }
            String verified = dev.meldrite.paper.compat.LegacyNameTransform.reflectionClassName(name);
            if (!verified.equals(name)) {
                try { Class.forName(verified, false, runtime); return verified; }
                catch (ClassNotFoundException ignored) { return null; }
            }
            // Class.forName is also used with array descriptors by legacy
            // reflection helpers for native array types.
            if (name.equals("[Lnet.minecraft.server.MinecraftServer$TickTimes;")
                    || name.equals("[Lnet.minecraft.server.v1_20_R1.MinecraftServer$TickTimes;")
                    || name.equals("[Lnet.minecraft.server.v1_20_R3.MinecraftServer$TickTimes;")) {
                return "[Ldev.meldrite.v1201.compat.LegacyTickTimes;";
            }
            if (name.equals("[dev.meldrite.v1201.compat.LegacyTickTimes]")) {
                return "[dev.meldrite.v1201.compat.LegacyTickTimes]";
            }
            if (name.equals("dev.meldrite.v1201.compat.LegacyTickTimes")) {
                try { runtime.loadClass(name); return name; } catch (ClassNotFoundException ignored) { return null; }
            }
            if (name.equals("dev.meldrite.v1201.compat.NativeEntityExtensions")
                    || name.equals("com.destroystokyo.paper.brigadier.BukkitBrigadierCommandSource")
                    || name.equals("com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent")
                    || name.equals("com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent")
                    || name.equals("io.papermc.paper.chunk.system.entity.EntityLookup")
                    || name.equals("dev.meldrite.paper.compat.DedicatedServerFacade")
                    || name.equals("dev.meldrite.paper.compat.WorldSpawnAbiTransform")
                    || name.equals("dev.meldrite.paper.MeldriteConfiguredClassLoader")
                    || name.equals("dev.meldrite.paper.facade.CraftItemStackAdapter")
                    || name.equals("dev.meldrite.paper.facade.EntityAdapter")
                    || name.equals("dev.meldrite.paper.facade.PlayerAdapter")
                    || name.equals("dev.meldrite.paper.facade.WorldAdapter")
                    || name.equals("io.papermc.paper.plugin.manager.PaperPluginManagerImpl")
                    || name.equals("dev.meldrite.paper.bootstrap.ProfileBootstrap$ProfileServer")) {
                try { runtime.loadClass(name); return name; } catch (ClassNotFoundException ignored) { return null; }
            }
            // Legacy libraries may use the runtime's remapped NBT
            // name directly after their constant-pool transform.  The aliases
            // mixin exposes the old reflective method names on this class.
            if (name.equals("net.minecraft.class_2487")
                    || name.equals("net.minecraft.nbt.NBTTagCompound")
                    || name.equals("net.minecraft.nbt.CompoundTag")) {
                String compound = runtimeName(mappings, "net.minecraft.class_2487");
                try { runtime.loadClass(compound); return compound; }
                catch (ClassNotFoundException ignored) { return null; }
            }
            if (name.equals("net.minecraft.world.entity.monster.EntitySlime")
                    || name.equals("net.minecraft.world.entity.monster.Slime")) {
                String slime = runtimeName(mappings, "net.minecraft.class_1621");
                try { runtime.loadClass(slime); return slime; }
                catch (ClassNotFoundException ignored) { return null; }
            }
            if (name.equals("net.minecraft.server.v1_20_R3.MinecraftServer$TickTimes")
                    || name.equals("net.minecraft.server.v1_20_R1.MinecraftServer$TickTimes")
                    || name.equals("net.minecraft.server.MinecraftServer$TickTimes")) {
                return "dev.meldrite.v1201.compat.LegacyTickTimes";
            }
            // DataFixerUpper types occur in native packet and codec signatures.
            // Use the runtime's definitions even when a plugin bundles its own copy.
            if (name.startsWith("com.mojang.brigadier.")
                    || name.startsWith("com.mojang.datafixers.")
                    || name.startsWith("com.mojang.serialization.")) {
                try { runtime.loadClass(name); return name; } catch (ClassNotFoundException ignored) { return null; }
            }
            if (name.startsWith("org.bukkit.craftbukkit.")) {
                try { runtime.loadClass(name); return name; }
                catch (ClassNotFoundException ignored) {
                    // Older package spellings can still resolve through the aliases below.
                }
            }
            if (name.equals("org.bukkit.craftbukkit.util.CraftMagicNumbers")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.util.CraftMagicNumbers")) {
                return "org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers";
            }
            if (name.equals("org.bukkit.craftbukkit.util.CraftNamespacedKey")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.util.CraftNamespacedKey")) {
                return "org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey";
            }
            if (name.equals("org.bukkit.craftbukkit.util.CraftChatMessage")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.util.CraftChatMessage")) {
                return "org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage";
            }
            if (name.equals("org.bukkit.craftbukkit.util.CraftRayTraceResult")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.util.CraftRayTraceResult")) {
                return "org.bukkit.craftbukkit.v1_20_R1.util.CraftRayTraceResult";
            }
            if (name.equals("org.bukkit.craftbukkit.CraftParticle")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.CraftParticle")) {
                return "org.bukkit.craftbukkit.v1_20_R1.CraftParticle";
            }
            if (name.equals("org.bukkit.craftbukkit.CraftFeatureFlag")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.CraftFeatureFlag")) {
                return "org.bukkit.craftbukkit.v1_20_R1.CraftFeatureFlag";
            }
            if (name.equals("org.bukkit.craftbukkit.CraftServer")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R1.CraftServer")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.CraftServer")) {
                return "org.bukkit.craftbukkit.v1_20_R1.CraftServer";
            }
            if (name.equals("org.bukkit.craftbukkit.CraftWorld")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R1.CraftWorld")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.CraftWorld")) {
                return "org.bukkit.craftbukkit.v1_20_R1.CraftWorld";
            }
            if (name.equals("org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity")) {
                return name.endsWith("CraftItemStack")
                        ? "org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack"
                        : "org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity";
            }
            if (name.equals("org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer")) return "org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer";
            if (name.equals("org.bukkit.craftbukkit.entity.CraftEntity")) return "org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity";
            if (name.equals("org.bukkit.craftbukkit.entity.CraftPlayer")) return "org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer";
            if (name.equals("org.bukkit.craftbukkit.CraftItemStack")
                    || name.equals("org.bukkit.craftbukkit.inventory.CraftItemStack")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack")
                    || name.equals("org.bukkit.craftbukkit.v1_20_R3.inventory.CraftItemStack")) {
                return "org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack";
            }
            if (name.equals("org.bukkit.craftbukkit.v1_20_R3.entity.CraftEntity")) return "org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity";
            if (name.equals("org.bukkit.craftbukkit.v1_20_R3.entity.CraftPlayer")) return "org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer";
            if (name.startsWith("org.bukkit.craftbukkit.v1_20_R1.")
                    || name.startsWith("org.bukkit.craftbukkit.v1_20_R3.")) {
                int prefixLength = name.startsWith("org.bukkit.craftbukkit.v1_20_R1.")
                        ? "org.bukkit.craftbukkit.v1_20_R1.".length()
                        : "org.bukkit.craftbukkit.v1_20_R3.".length();
                String suffix = name.substring(prefixLength);
                return switch (suffix) {
                    case "inventory.CraftItemStack" -> "org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack";
                    case "entity.CraftEntity" -> "org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity";
                    case "entity.CraftPlayer" -> "org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer";
                    case "CraftWorld" -> "org.bukkit.craftbukkit.v1_20_R1.CraftWorld";
                    default -> null;
                };
            }
            if (name.startsWith("net.minecraft.server.v1_20_R1.")
                    || name.startsWith("net.minecraft.server.v1_20_R3.")) {
                String suffix = name.substring("net.minecraft.server.v1_20_R1.".length());
                if (name.startsWith("net.minecraft.server.v1_20_R3.")) {
                    suffix = name.substring("net.minecraft.server.v1_20_R3.".length());
                }
                if (suffix.equals("MinecraftServer")) return "net.minecraft.server.MinecraftServer";
            }
            if (name.startsWith("org.slf4j.") || name.startsWith("io.netty.") || name.startsWith("org.apache.commons.lang.")) {
                try { runtime.loadClass(name); return name; } catch (ClassNotFoundException ignored) { return null; }
            }
            if (name.startsWith("com.mojang.authlib.")) {
                try { runtime.loadClass(name); return name; } catch (ClassNotFoundException ignored) { return null; }
            }
            // Older NMS callers use pre-Mojang package names.
            // Resolve stable 1.20.1 concepts through the active Target namespace.
            String lookup = name.startsWith("net.minecraft.") ? name.substring("net.minecraft.".length()) : name;
            String legacy = switch (lookup) {
                case "network.EnumProtocol", "network.ConnectionProtocol" -> "net.minecraft.class_2539";
                case "network.Connection", "network.NetworkManager" -> "net.minecraft.class_2535";
                case "server.network.ServerConnection", "server.network.ServerConnectionListener",
                     "ServerConnection", "network.ServerConnection" -> "net.minecraft.class_3242";
                case "network.protocol.Packet", "network.Packet" -> "net.minecraft.class_2596";
                case "network.protocol.EnumProtocolDirection", "network.protocol.PacketFlow" -> "net.minecraft.class_2598";
                case "network.chat.IChatBaseComponent", "network.chat.IChatbaseComponent", "network.chat.Component" -> "net.minecraft.class_2561";
                case "server.v1_20_R3.IChatBaseComponent", "server.v1_20_R1.IChatBaseComponent" -> "net.minecraft.class_2561";
                case "server.v1_20_R3.ChatMessageType", "network.chat.ChatMessageType", "network.chat.ChatType" -> "net.minecraft.class_2556";
                case "network.chat.ChatComponentText", "network.chat.TextComponent" -> "net.minecraft.class_2561";
                case "network.protocol.game.PacketPlayOutEntityTeleport",
                     "network.protocol.game.ClientboundTeleportEntityPacket" -> "net.minecraft.class_2777";
                case "network.protocol.game.PacketPlayOutSpawnEntity",
                     "network.protocol.game.ClientboundAddEntityPacket" -> "net.minecraft.class_2604";
                case "world.level.IBlockAccess", "world.level.BlockGetter" -> "net.minecraft.class_1922";
                case "world.entity.Entity" -> "net.minecraft.class_1297";
                case "world.entity.EntityLiving" -> "net.minecraft.class_1309";
                case "world.entity.monster.EntitySlime", "world.entity.monster.Slime" -> "net.minecraft.class_1621";
                case "world.entity.player.EntityHuman", "world.entity.player.Player" -> "net.minecraft.class_1657";
                case "world.entity.LivingEntity" -> "net.minecraft.class_1309";
                case "world.entity.AreaEffectCloud", "world.entity.EntityAreaEffectCloud" -> "net.minecraft.class_1295";
                case "server.level.EntityPlayer", "server.level.ServerPlayer", "server.network.ServerPlayer" -> "net.minecraft.class_3222";
                case "world.entity.decoration.EntityArmorStand", "world.entity.decoration.ArmorStand" -> "net.minecraft.class_1531";
                case "server.level.ServerLevel", "world.level.WorldServer" -> "net.minecraft.class_3218";
                case "server.MinecraftServer" -> "net.minecraft.server.MinecraftServer";
                case "server.network.PlayerConnection" -> "net.minecraft.class_3244";
                case "server.v1_20_R3.Entity", "server.v1_20_R1.Entity" -> "net.minecraft.class_1297";
                case "server.v1_20_R3.Packet", "server.v1_20_R1.Packet" -> "net.minecraft.class_2596";
                case "server.v1_20_R3.IRegistry", "core.IRegistry", "core.Registry" -> "net.minecraft.class_2378";
                case "server.v1_20_R3.IRegistryWritable", "core.IRegistryWritable", "core.WritableRegistry" -> "net.minecraft.class_2385";
                case "core.IRegistryCustom", "core.RegistryAccess" -> "net.minecraft.class_5455";
                case "core.registries.BuiltInRegistries" -> "net.minecraft.class_7923";
                case "core.Holder" -> "net.minecraft.class_6880";
                case "resources.ResourceKey" -> "net.minecraft.class_5321";
                case "server.v1_20_R3.MinecraftKey", "resources.MinecraftKey", "resources.ResourceLocation" -> "net.minecraft.class_2960";
                case "server.v1_20_R3.WorldServer", "server.level.WorldServer" -> "net.minecraft.class_3218";
                case "world.level.Level" -> "net.minecraft.class_1937";
                case "server.v1_20_R3.Vec3D", "world.phys.Vec3D", "world.phys.Vec3" -> "net.minecraft.class_243";
                case "server.v1_20_R3.NBTTagCompound", "nbt.CompoundTag", "nbt.NBTTagCompound" -> "net.minecraft.class_2487";
                case "server.v1_20_R3.NBTTagList", "nbt.ListTag", "nbt.NBTTagList" -> "net.minecraft.class_2499";
                case "server.v1_20_R3.ItemStack", "world.item.ItemStack" -> "net.minecraft.class_1799";
                case "server.v1_20_R3.EnumHand", "world.EnumHand", "world.InteractionHand" -> "net.minecraft.class_1268";
                case "network.PacketDataSerializer" -> "net.minecraft.class_2540";
                case "network.protocol.game.ClientboundSetActionBarTextPacket" -> "net.minecraft.class_5894";
                case "network.protocol.game.ClientboundSetTitleTextPacket" -> "net.minecraft.class_5888";
                case "network.protocol.game.ClientboundSetSubtitleTextPacket" -> "net.minecraft.class_5889";
                case "network.protocol.game.ClientboundClearTitlesPacket" -> "net.minecraft.class_5890";
                case "network.protocol.game.ClientboundSetTitlesAnimationPacket" -> "net.minecraft.class_5891";
                case "network.protocol.game.ClientboundTabListPacket" -> "net.minecraft.class_5892";
                case "server.v1_20_R3.PacketPlayOutEntitySound", "network.protocol.game.PacketPlayOutEntitySound", "network.protocol.game.ClientboundSoundEntityPacket" -> "net.minecraft.class_2675";
                case "server.v1_20_R3.PacketPlayOutOpenBook", "network.protocol.game.PacketPlayOutOpenBook", "network.protocol.game.ClientboundOpenBookPacket" -> "net.minecraft.class_2793";
                case "server.dedicated.DedicatedServer", "server.dedicated.MinecraftDedicatedServer" -> "net.minecraft.class_3176";
                case "nbt.MojangsonParser" -> "net.minecraft.class_2522";
                case "nbt.NbtIo", "nbt.NBTCompressedStreamTools" -> "net.minecraft.class_2507";
                case "world.level.World" -> "net.minecraft.class_1937";
                case "nbt.NBTBase" -> "net.minecraft.class_2520";
                case "nbt.NBTTagString" -> "net.minecraft.class_2519";
                case "world.level.block.entity.BlockEntityType" -> "net.minecraft.class_2591";
                default -> null;
            };
            if (legacy != null) {
                String mapped = runtimeName(mappings, legacy);
                try { runtime.loadClass(mapped); return mapped; } catch (ClassNotFoundException ignored) { return null; }
            }
            if (!name.startsWith("net.minecraft.")) return fallback.apply(name);
            // A transformed plugin may already refer to intermediary names.
            // Never feed those names into unmapClassName: that converts a valid
            // intermediary class (class_3244) into an official short name (aiy).
            if (name.matches("net\\.minecraft\\.class_[0-9]+(?:\\$class_[0-9]+)*")) {
                String mapped = runtimeName(mappings, name);
                try { runtime.loadClass(mapped); return mapped; } catch (ClassNotFoundException ignored) { return null; }
            }
            return fallback.apply(name);
        });
    }

    private static String runtimeName(LegacyMappings.RuntimeNamespace mappings, String name) {
        return mappings.className(name.replace('.', '/')).replace('/', '.');
    }
}
