package dev.meldrite.v1201.bootstrap;

import com.destroystokyo.paper.brigadier.BukkitBrigadierCommandSource;
import dev.meldrite.v1201.bridge.HookGateway;
import dev.meldrite.v1201.bridge.HookHealthVerifier;
import dev.meldrite.v1201.bridge.HookHealthVerifier.Binding;
import dev.meldrite.v1201.bridge.HungerManagerPaperAccess;
import dev.meldrite.v1201.bridge.PlayerInventoryViewersAccess;
import dev.meldrite.v1201.compat.ChunkGeneratorBiomeAccess;
import dev.meldrite.v1201.compat.EntitySpawnReasonAccess;
import dev.meldrite.v1201.compat.MobNativeAccess;
import dev.meldrite.v1201.compat.NativeBlockEntityPersistentDataAccess;
import dev.meldrite.v1201.compat.NativeChunkPersistentDataAccess;
import dev.meldrite.v1201.compat.NativeChunkPopulationAccess;
import dev.meldrite.v1201.compat.NativeConnectionAccess;
import dev.meldrite.v1201.compat.NativeEntitySectionAccess;
import dev.meldrite.v1201.compat.NativeInventoryRecipeAccess;
import dev.meldrite.v1201.compat.NativePlayerConnectionAccess;
import dev.meldrite.v1201.compat.NativePlayerMiningState;
import dev.meldrite.v1201.compat.NativeProjectileSource;
import dev.meldrite.v1201.compat.NativeRecipeManagerAccess;
import dev.meldrite.v1201.compat.PaperDamageSourceAccess;
import dev.meldrite.v1201.compat.PaperEntityAccess;
import dev.meldrite.v1201.compat.PaperItemAccess;
import dev.meldrite.v1201.compat.PaperLivingPickupAccess;
import dev.meldrite.v1201.compat.PaperPlayerAccess;
import dev.meldrite.v1201.compat.PaperPlayerProfileAccess;
import dev.meldrite.v1201.compat.ScreenHandlerBukkitViewAccess;
import dev.meldrite.v1201.compat.ScreenHandlerQuickCraftAccess;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import dev.meldrite.v1201.compat.WorldLifecycleAccess;
import dev.meldrite.v1201.compat.WorldStorageAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.storage.LevelStorageSource;

/** Metadata-only obligations shared by the active Fabric and Forge hooks at the native started callback. */
final class NativeHookHealth {
    private NativeHookHealth() {}

    /** Called on the server thread after native worlds exist and before POSTWORLD plugins are enabled. */
    static int verify(MinecraftServer server, HookGateway gateway) {
        // Class literals request type metadata. Suppliers attach linkage failures to a hook name.
        List<Binding> bindings = new ArrayList<>(List.of(
                new Binding("world.bukkit-access", () -> Level.class, () -> WorldBukkitAccess.class),
                new Binding("world.lifecycle-access", () -> ServerLevel.class, () -> WorldLifecycleAccess.class),
                new Binding("world.storage-access", () -> LevelStorageSource.LevelStorageAccess.class,
                        () -> WorldStorageAccess.class),
                new Binding("world.generator-biome-access", () -> ChunkGenerator.class,
                        () -> ChunkGeneratorBiomeAccess.class),
                new Binding("chunk.persistent-data-access", () -> ChunkAccess.class,
                        () -> NativeChunkPersistentDataAccess.class),
                new Binding("chunk.population-state-access", () -> ChunkAccess.class,
                        () -> NativeChunkPopulationAccess.class),
                new Binding("block-entity.persistent-data-access", () -> BlockEntity.class,
                        () -> NativeBlockEntityPersistentDataAccess.class),
                new Binding("entity.paper-access", () -> Entity.class, () -> PaperEntityAccess.class),
                new Binding("entity.spawn-reason-access", () -> Entity.class, () -> EntitySpawnReasonAccess.class),
                new Binding("entity.generation-section-access", () -> PersistentEntitySectionManager.class,
                        () -> NativeEntitySectionAccess.class),
                new Binding("living-entity.pickup-access", () -> LivingEntity.class, () -> PaperLivingPickupAccess.class),
                new Binding("mob.native-access", () -> Mob.class, () -> MobNativeAccess.class),
                new Binding("player.paper-access", () -> ServerPlayer.class, () -> PaperPlayerAccess.class),
                new Binding("player.profile-access", () -> Player.class, () -> PaperPlayerProfileAccess.class),
                new Binding("player.mining-state-access", () -> ServerPlayerGameMode.class,
                        () -> NativePlayerMiningState.class),
                new Binding("player.inventory-viewers-access", () -> Inventory.class,
                        () -> PlayerInventoryViewersAccess.class),
                new Binding("player.hunger-access", () -> FoodData.class, () -> HungerManagerPaperAccess.class),
                new Binding("item-entity.paper-access", () -> ItemEntity.class, () -> PaperItemAccess.class),
                new Binding("projectile.source-access", () -> Projectile.class, () -> NativeProjectileSource.class),
                new Binding("container.bukkit-view-access", () -> AbstractContainerMenu.class,
                        () -> ScreenHandlerBukkitViewAccess.class),
                new Binding("container.quick-craft-access", () -> AbstractContainerMenu.class,
                        () -> ScreenHandlerQuickCraftAccess.class),
                new Binding("recipe.manager-access", () -> RecipeManager.class, () -> NativeRecipeManagerAccess.class),
                new Binding("inventory.recipe-access", () -> Container.class, () -> NativeInventoryRecipeAccess.class),
                new Binding("damage-source.paper-access", () -> DamageSource.class, () -> PaperDamageSourceAccess.class),
                new Binding("network.connection-access", () -> Connection.class, () -> NativeConnectionAccess.class),
                new Binding("network.player-connection-access", () -> ServerGamePacketListenerImpl.class,
                        () -> NativePlayerConnectionAccess.class),
                new Binding("command.bukkit-source-access", () -> CommandSourceStack.class,
                        () -> BukkitBrigadierCommandSource.class),
                new Binding("recipe.active-manager-access", () -> typeOf(server.getRecipeManager()),
                        () -> NativeRecipeManagerAccess.class)
        ));
        // Read only existing objects. Access methods can lazily create facade or persistent state, so use their types.
        for (ServerLevel world : server.getAllLevels()) {
            String worldName = "world.active[" + world.dimension().location() + "]";
            bindings.add(new Binding(worldName + ".bukkit-access", world::getClass, () -> WorldBukkitAccess.class));
            bindings.add(new Binding(worldName + ".lifecycle-access", world::getClass, () -> WorldLifecycleAccess.class));
            bindings.add(new Binding(worldName + ".generator-biome-access",
                    () -> typeOf(world.getChunkSource().getGenerator()), () -> ChunkGeneratorBiomeAccess.class));
        }
        HookHealthVerifier.verify(gateway, bindings);
        return bindings.size();
    }

    private static Class<?> typeOf(Object value) {
        return value == null ? null : value.getClass();
    }
}
