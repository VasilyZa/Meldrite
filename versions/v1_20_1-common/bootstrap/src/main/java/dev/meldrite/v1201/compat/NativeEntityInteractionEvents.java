package dev.meldrite.v1201.compat;

import com.mojang.datafixers.util.Pair;
import java.util.Arrays;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.CraftEquipmentSlot;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.util.Vector;

/** Retains the native packet handler and coordinates only its right-click decisions. */
public final class NativeEntityInteractionEvents {
    private NativeEntityInteractionEvents() { }

    public static ServerboundInteractPacket.Handler wrap(ServerPlayer player, Entity entity, ServerboundInteractPacket.Handler handler) {
        if (!NativeEntityExtensions.eventsAvailable()
                || PlayerInteractEntityEvent.getHandlerList().getRegisteredListeners().length == 0
                && PlayerInteractAtEntityEvent.getHandlerList().getRegisteredListeners().length == 0) return handler;
        return new ServerboundInteractPacket.Handler() {
            @Override public void onInteraction(InteractionHand hand) {
                interact(hand, null, () -> handler.onInteraction(hand));
            }

            @Override public void onInteraction(InteractionHand hand, Vec3 position) {
                interact(hand, position, () -> handler.onInteraction(hand, position));
            }

            @Override public void onAttack() { handler.onAttack(); }

            private void interact(InteractionHand hand, Vec3 position, Runnable action) {
                if (!player.getItemInHand(hand).isItemEnabled(player.serverLevel().enabledFeatures())) return;
                NativeEntityInteractionPlatform.interact(new Attempt(player, entity, hand, position), action);
            }
        };
    }

    public static final class Attempt {
        private final ServerPlayer player;
        private final Entity entity;
        private final InteractionHand hand;
        private final Vec3 hit;
        private final ServerLevel level;
        private boolean dispatched;

        private Attempt(ServerPlayer player, Entity entity, InteractionHand hand, Vec3 hit) {
            this.player = player;
            this.entity = entity;
            this.hand = hand;
            this.hit = hit;
            this.level = player.serverLevel();
        }

        public boolean matches(net.minecraft.world.entity.player.Player owner, Entity target, InteractionHand usedHand, Vec3 position) {
            return !dispatched && player == owner && entity == target && hand == usedHand && java.util.Objects.equals(hit, position);
        }

        public boolean spectator() { return player.isSpectator(); }

        public boolean dispatch(boolean platformCancelled) {
            dispatched = true;
            NativeEntityExtensions.requireThread(player);
            if (player.isRemoved() || entity.isRemoved() || player.serverLevel() != level || entity.level() != level) return false;
            ItemStack held = player.getItemInHand(hand);
            ItemStack snapshot = held.copy();
            Vec3 playerPosition = player.position();
            Vec3 targetPosition = entity.position();
            var facade = (Player) NativeEntityExtensions.bukkit(player);
            var target = NativeEntityExtensions.bukkit(entity);
            PlayerInteractEntityEvent event = hit == null
                    ? new PlayerInteractEntityEvent(facade, target, CraftEquipmentSlot.getHand(hand))
                    : new PlayerInteractAtEntityEvent(facade, target, new Vector(hit.x, hit.y, hit.z), CraftEquipmentSlot.getHand(hand));
            event.setCancelled(platformCancelled);
            Bukkit.getPluginManager().callEvent(event);
            boolean accepted = !platformCancelled && !event.isCancelled() && !player.isRemoved() && !entity.isRemoved()
                    && player.serverLevel() == level && entity.level() == level
                    && player.position().equals(playerPosition) && entity.position().equals(targetPosition)
                    && player.getItemInHand(hand) == held && ItemStack.matches(held, snapshot);
            if (!accepted) resynchronize(snapshot);
            return accepted;
        }

        private void resynchronize(ItemStack held) {
            player.containerMenu.sendAllDataToRemote();
            if (player.serverLevel() != level || entity.level() != level || entity.isRemoved()) return;
            if (held.is(Items.WATER_BUCKET) && entity instanceof Bucketable) {
                player.connection.send(entity.getAddEntityPacket());
            }
            if (entity instanceof Mob mob) {
                player.connection.send(new ClientboundSetEntityLinkPacket(entity, mob.getLeashHolder()));
            }
            var values = ((NativeEntityDataAccess) entity.getEntityData()).meldrite$allValues();
            if (!values.isEmpty()) player.connection.send(new ClientboundSetEntityDataPacket(entity.getId(), values));
            if (entity instanceof LivingEntity living) {
                player.connection.send(new ClientboundSetEquipmentPacket(entity.getId(), Arrays.stream(EquipmentSlot.values())
                        .map(slot -> Pair.of(slot, living.getItemBySlot(slot).copy())).toList()));
            }
        }
    }
}
