package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.CraftEquipmentSlot;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerBucketEntityEvent;

/** Coordinates the callback before native bucket consumption and entity removal. */
public final class NativeBucketEntityEvents {
    private static final ThreadLocal<Attempt> CURRENT = new ThreadLocal<>();

    private NativeBucketEntityEvents() { }

    public static Optional<InteractionResult> pickup(Player player, InteractionHand hand, LivingEntity entity,
            Operation<Optional<InteractionResult>> original) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(entity.level() instanceof ServerLevel world)
                || player.level() != world || !NativeEntityExtensions.eventsAvailable()
                || PlayerBucketEntityEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return original.call(player, hand, entity);
        }
        NativeEntityExtensions.requireThread(world);
        Attempt previous = CURRENT.get();
        for (Attempt attempt = previous; attempt != null; attempt = attempt.previous) {
            if (attempt.entity == entity || attempt.player == player) return Optional.of(InteractionResult.FAIL);
        }
        Attempt attempt = new Attempt(serverPlayer, hand, entity, world, previous);
        CURRENT.set(attempt);
        try {
            return original.call(player, hand, entity);
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static void sound(LivingEntity entity, SoundEvent sound, float volume, float pitch,
            Operation<Void> original) {
        Attempt attempt = CURRENT.get();
        if (attempt == null || attempt.entity != entity) {
            original.call(entity, sound, volume, pitch);
            return;
        }
        if (attempt.sound != null) throw new IllegalStateException("BUCKET_ENTITY_SOUND_BOUNDARY_CHANGED");
        attempt.sound = () -> original.call(entity, sound, volume, pitch);
    }

    /** A null decision rejects this attempt. An empty stack is a valid plugin-selected result. */
    public static ItemStack prepare(LivingEntity entity, ItemStack bucket) {
        Attempt attempt = CURRENT.get();
        if (attempt == null || attempt.entity != entity) return bucket;
        if (attempt.dispatched) throw new IllegalStateException("BUCKET_ENTITY_EVENT_REENTRY");
        attempt.dispatched = true;
        if (!attempt.current()) {
            attempt.resync();
            return null;
        }
        CompoundTag entityData = entity.saveWithoutId(new CompoundTag()).copy();
        Vec3 playerPosition = attempt.player.position();
        var event = new PlayerBucketEntityEvent(
                (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(attempt.player),
                NativeEntityExtensions.bukkit(entity), CraftItemStack.asBukkitCopy(attempt.held),
                CraftItemStack.asBukkitCopy(bucket), CraftEquipmentSlot.getHand(attempt.hand));
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !attempt.current() || !attempt.player.position().equals(playerPosition)
                || !entityData.equals(entity.saveWithoutId(new CompoundTag()))) {
            attempt.resync();
            return null;
        }
        ItemStack selected = CraftItemStack.asNMSCopy(event.getEntityBucket());
        if (attempt.sound == null) throw new IllegalStateException("BUCKET_ENTITY_SOUND_BOUNDARY_MISSING");
        attempt.sound.run();
        if (!attempt.current() || !attempt.player.position().equals(playerPosition)
                || !entityData.equals(entity.saveWithoutId(new CompoundTag()))) {
            attempt.resync();
            return null;
        }
        // Preserve the native object and its capability instances when the callback kept its data.
        return bucket.save(new CompoundTag()).equals(selected.save(new CompoundTag())) ? bucket : selected;
    }

    private static final class Attempt {
        final Attempt previous;
        final ServerPlayer player;
        final InteractionHand hand;
        final LivingEntity entity;
        final ServerLevel world;
        final Vec3 entityPosition;
        final ItemStack held;
        final CompoundTag heldData;
        Runnable sound;
        boolean dispatched;

        Attempt(ServerPlayer player, InteractionHand hand, LivingEntity entity, ServerLevel world, Attempt previous) {
            this.player = player;
            this.hand = hand;
            this.entity = entity;
            this.world = world;
            this.previous = previous;
            entityPosition = entity.position();
            held = player.getItemInHand(hand);
            heldData = held.save(new CompoundTag()).copy();
        }

        boolean current() {
            return !player.isRemoved() && player.isAlive() && !entity.isRemoved() && entity.isAlive()
                    && player.level() == world && entity.level() == world && entity.position().equals(entityPosition)
                    && player.getItemInHand(hand) == held && heldData.equals(held.save(new CompoundTag()));
        }

        void resync() {
            player.containerMenu.sendAllDataToRemote();
            if (player.level() != world || entity.level() != world || entity.isRemoved()) return;
            player.connection.send(entity.getAddEntityPacket());
            var values = ((NativeEntityDataAccess) entity.getEntityData()).meldrite$allValues();
            if (!values.isEmpty()) player.connection.send(new ClientboundSetEntityDataPacket(entity.getId(), values));
        }
    }
}
