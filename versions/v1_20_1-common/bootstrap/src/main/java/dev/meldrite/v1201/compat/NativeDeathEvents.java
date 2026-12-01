package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.craftbukkit.v1_20_R1.CraftSound;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

/** Runs native loot generation once and coordinates its deferred publications with Bukkit. */
public final class NativeDeathEvents {
    private static final ThreadLocal<Death> DEATHS = new ThreadLocal<>();
    private static final ThreadLocal<Hurt> HURTS = new ThreadLocal<>();

    private NativeDeathEvents() { }

    public static void die(LivingEntity entity, DamageSource source, Operation<Void> original) {
        // Same-entity reentry is rejected even while Forge is deciding LivingDeathEvent.
        if (find(entity) != null) return;
        if (!available(entity) || (!(entity instanceof ServerPlayer) && access(entity).meldrite$isDeathStarted())) {
            original.call(source);
            return;
        }
        requireThread(entity);
        Death previous = DEATHS.get();
        DEATHS.set(new Death(entity, (ServerLevel) entity.level(), previous));
        try {
            original.call(source);
        } finally {
            if (previous == null) DEATHS.remove();
            else DEATHS.set(previous);
        }
    }

    public static boolean hurt(LivingEntity entity, DamageSource source, float amount,
                               Operation<Boolean> original) {
        if (find(entity) != null) return false;
        if (!available(entity)) return original.call(source, amount);
        requireThread(entity);
        Hurt previous = HURTS.get();
        Hurt hurt = new Hurt(entity, previous);
        HURTS.set(hurt);
        boolean completed = false;
        try {
            boolean result = original.call(source, amount);
            completed = true;
            return result;
        } finally {
            if (previous == null) HURTS.remove();
            else HURTS.set(previous);
            // A native veto or a die override that never reaches our event keeps native sound.
            if (completed && !hurt.soundHandled && hurt.sound != null) hurt.sound.playOriginal();
        }
    }

    public static boolean deferDeathSound(LivingEntity entity, SoundEvent sound, float volume,
                                          float pitch, Operation<Void> original) {
        for (Hurt hurt = HURTS.get(); hurt != null; hurt = hurt.previous) {
            if (hurt.entity == entity) {
                hurt.sound = new DeathSound(entity, sound, entity.getSoundSource(), volume, pitch, original);
                return true;
            }
        }
        return false;
    }

    public static void loot(LivingEntity entity, DamageSource source, Operation<Void> original) {
        Death death = find(entity);
        if (death == null) {
            original.call(entity, source);
            return;
        }
        generate(death, () -> original.call(entity, source));
    }

    /** The player override needs its event before native death packets and inventory loss. */
    public static void playerLoot(ServerPlayer player, Runnable original) {
        Death death = find(player);
        if (death == null) throw new IllegalStateException("PLAYER_DEATH_SCOPE_MISSING");
        generate(death, original);
    }

    private static void generate(Death death, Runnable original) {
        if (death.phase != Phase.STARTED) throw new IllegalStateException("DEATH_LOOT_REENTRY");
        death.phase = Phase.GENERATING;
        original.run();
        death.phase = Phase.CALLBACK;
        dispatch(death);
        death.phase = Phase.DONE;
    }

    public static boolean stopDeath(LivingEntity entity) {
        Death death = find(entity);
        return death != null && death.stopDeath;
    }

    public static boolean collecting(LivingEntity entity) {
        Death death = find(entity);
        return death != null && death.phase == Phase.GENERATING;
    }

    public static boolean deferItem(Entity owner, ItemEntity item, Consumer<ItemEntity> publisher) {
        Death death = find(owner);
        if (death == null || death.phase != Phase.GENERATING) return false;
        if (death.itemIdentities.put(item, Boolean.TRUE) == null) {
            Drop merged = death.mergedDrops.get(item);
            death.items.add(merged == null ? new Drop(item, publisher) : merged);
        }
        return true;
    }

    public static void itemPublisher(LivingEntity entity, Consumer<ItemEntity> publisher) {
        Death death = generating(entity);
        if (death != null) death.itemPublisher = publisher;
    }

    public static void nativeDropsResult(LivingEntity entity, boolean cancelled) {
        Death death = generating(entity);
        if (death != null) death.itemsVetoed |= cancelled;
    }

    /** Menu drops precede Forge's capture scope and must join its one LivingDrops decision. */
    public static void mergeNativeDrops(LivingEntity entity, Collection<ItemEntity> drops) {
        Death death = generating(entity);
        if (death == null) return;
        var present = new IdentityHashMap<ItemEntity, Boolean>();
        for (ItemEntity item : drops) present.put(item, Boolean.TRUE);
        for (Drop drop : death.items) {
            if (present.put(drop.entity, Boolean.TRUE) == null) drops.add(drop.entity);
            death.mergedDrops.put(drop.entity, drop);
        }
        // The final Forge collection owns additions, edits, removals and veto from here on.
        death.items.clear();
        death.itemIdentities.clear();
    }

    public static void experienceFallback(LivingEntity entity, IntUnaryOperator filter, boolean publishBeforeItems) {
        Death death = find(entity);
        if (death != null && (death.phase == Phase.STARTED || death.phase == Phase.GENERATING)) {
            death.experienceFilter = filter;
            death.experienceBeforeItems = publishBeforeItems;
        }
    }

    public static void nativeExperienceResult(LivingEntity entity, boolean cancelled) {
        Death death = generating(entity);
        if (death != null) death.nextExperienceVetoed = cancelled;
    }

    public static boolean deferExperience(LivingEntity entity, ServerLevel world, Vec3 position,
                                           int amount, Operation<Void> original) {
        Death death = generating(entity);
        if (death == null) return false;
        death.experience.add(new Experience(world, position, Math.max(0, amount),
                death.nextExperienceVetoed, original));
        death.nextExperienceVetoed = false;
        return true;
    }

    private static void dispatch(Death death) {
        LivingEntity entity = death.entity;
        DeathSound sound = takeSound(entity);
        if (entity.isRemoved() || entity.level() != death.world || !NativePlayerDeathEvents.matches(entity)) {
            death.stopDeath = true;
            return;
        }
        SourceState source = new SourceState(entity);
        var apiDrops = new ArrayList<org.bukkit.inventory.ItemStack>();
        var originals = new IdentityHashMap<org.bukkit.inventory.ItemStack, Drop>();
        var itemStates = new IdentityHashMap<ItemEntity, ItemState>();
        if (!death.itemsVetoed) {
            for (Drop drop : death.items) {
                ItemEntity item = drop.entity;
                // Already-published or removed objects cannot be made into detached drops.
                if (!detached(item, death.world) || item.getItem().isEmpty()) continue;
                itemStates.put(item, new ItemState(item));
                var stack = CraftItemStack.asCraftMirror(item.getItem().copy());
                apiDrops.add(stack);
                originals.put(stack, drop);
            }
        }
        int experience = initialExperience(death);
        EntityDeathEvent event = entity instanceof ServerPlayer player
                ? NativePlayerDeathEvents.event(player, apiDrops, experience)
                : new EntityDeathEvent((org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity), apiDrops, experience);
        event.setReviveHealth(Math.min(1D, entity.getMaxHealth()));
        if (sound != null) {
            event.setShouldPlayDeathSound(true);
            event.setDeathSound(CraftSound.getBukkit(sound.sound));
            event.setDeathSoundCategory(SoundCategory.valueOf(sound.category.name()));
            event.setDeathSoundVolume(sound.volume);
            event.setDeathSoundPitch(sound.pitch);
        }
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            death.stopDeath = true;
            if (!(entity instanceof ServerPlayer) || source.matches(entity)) {
                revive(death, source, event.getReviveHealth());
            } else {
                stopAfterCallback(death);
            }
            return;
        }
        if (!source.matches(entity) || !NativePlayerDeathEvents.matches(entity)
                || !unchanged(itemStates.values(), death.world)) {
            stopAfterCallback(death);
            return;
        }

        // Convert the complete edited list before changing any retained native ItemEntity.
        List<Publication> publications = publications(death, event, originals, itemStates);
        SoundPlayback soundPlayback = soundPlayback(event);
        int editedExperience = Math.max(0, event.getDroppedExp());
        if (event instanceof PlayerDeathEvent playerEvent) {
            NativePlayerDeathEvents.prepareCommit((ServerPlayer) entity, playerEvent);
            if (!playerEvent.shouldDropExperience()) editedExperience = 0;
        }
        if (!source.matches(entity) || !NativePlayerDeathEvents.matches(entity)
                || !unchanged(itemStates.values(), death.world)) {
            stopAfterCallback(death);
            return;
        }
        death.phase = Phase.COMMITTING;
        if (entity instanceof ServerPlayer player) NativePlayerDeathEvents.commit(player);
        if (!source.matches(entity)) {
            stopAfterCallback(death);
            return;
        }
        if (death.experienceBeforeItems) publishExperience(death, source, editedExperience);
        for (Publication publication : publications) {
            if (!source.matches(entity) || !publication.state.matches(death.world)) {
                stopAfterCallback(death);
                return;
            }
            if (!ItemStack.matches(publication.entity.getItem(), publication.stack)) {
                publication.entity.setItem(publication.stack);
            }
            publication.publisher.accept(publication.entity);
        }
        if (!source.matches(entity)) {
            stopAfterCallback(death);
            return;
        }
        if (!death.experienceBeforeItems) publishExperience(death, source, editedExperience);
        if (!source.matches(entity)) {
            stopAfterCallback(death);
            return;
        }
        if (soundPlayback != null) playSound(death, soundPlayback, sound);
        if (!source.matches(entity)) {
            stopAfterCallback(death);
            return;
        }
        if (entity instanceof ServerPlayer player) NativePlayerDeathEvents.complete(player);
    }

    private static List<Publication> publications(Death death, EntityDeathEvent event,
                                                   IdentityHashMap<org.bukkit.inventory.ItemStack, Drop> originals,
                                                   IdentityHashMap<ItemEntity, ItemState> states) {
        var result = new ArrayList<Publication>();
        if (death.itemsVetoed) return result;
        var retained = new IdentityHashMap<ItemEntity, Boolean>();
        for (org.bukkit.inventory.ItemStack stack : event.getDrops()) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) continue;
            Drop original = originals.get(stack);
            if (original != null && event instanceof PlayerDeathEvent playerEvent
                    && NativePlayerDeathEvents.retainInventoryDrop((ServerPlayer) death.entity,
                    original.entity, playerEvent.getKeepInventory())) continue;
            ItemStack nativeStack = CraftItemStack.asNMSCopy(stack);
            if (nativeStack.isEmpty()) continue;
            if (original != null && retained.put(original.entity, Boolean.TRUE) == null) {
                result.add(new Publication(original.entity, nativeStack, original.publisher, states.get(original.entity)));
            } else {
                var item = new ItemEntity(death.world, death.entity.getX(), death.entity.getY(),
                        death.entity.getZ(), nativeStack);
                item.setDefaultPickUpDelay();
                result.add(new Publication(item, nativeStack, death.itemPublisher, new ItemState(item)));
            }
        }
        return result;
    }

    private static int initialExperience(Death death) {
        long total = 0;
        for (Experience experience : death.experience) {
            if (!experience.vetoed) total += experience.amount;
        }
        if (total > Integer.MAX_VALUE) throw new IllegalStateException("DEATH_EXPERIENCE_OVERFLOW");
        return (int) total;
    }

    private static void publishExperience(Death death, SourceState source, int amount) {
        if (death.experience.isEmpty()) {
            if (amount == 0) return;
            // Bukkit may introduce experience even when the native reward gate yielded none.
            // Forge installs its native factory here so that this grant also reaches Mod hooks.
            int filtered = Math.max(0, death.experienceFilter.applyAsInt(amount));
            if (source.matches(death.entity)) {
                ExperienceOrb.award(death.world, death.entity.position(), filtered);
            }
            return;
        }
        int lastAllowed = -1;
        for (int index = 0; index < death.experience.size(); index++) {
            if (!death.experience.get(index).vetoed) lastAllowed = index;
        }
        int remaining = amount;
        for (int index = 0; index < death.experience.size(); index++) {
            if (!source.matches(death.entity)) return;
            Experience experience = death.experience.get(index);
            int awarded = 0;
            if (!experience.vetoed) {
                awarded = index == lastAllowed ? remaining : Math.min(remaining, experience.amount);
                remaining -= awarded;
            }
            experience.publisher.call(experience.world, experience.position, awarded);
        }
    }

    private static SoundPlayback soundPlayback(EntityDeathEvent event) {
        if (!event.shouldPlayDeathSound() || event.getDeathSound() == null
                || event.getDeathSoundCategory() == null) return null;
        float volume = event.getDeathSoundVolume();
        float pitch = event.getDeathSoundPitch();
        if (!Float.isFinite(volume) || volume < 0 || !Float.isFinite(pitch)) {
            throw new IllegalArgumentException("INVALID_DEATH_SOUND_PARAMETERS");
        }
        SoundEvent sound = CraftSound.getSoundEffect(event.getDeathSound());
        SoundSource category = SoundSource.valueOf(event.getDeathSoundCategory().name());
        return new SoundPlayback(sound, category, volume, pitch);
    }

    private static void playSound(Death death, SoundPlayback sound, DeathSound original) {
        if (original != null && sound.category == death.entity.getSoundSource()) {
            original.publisher.call(death.entity, sound.sound, sound.volume, sound.pitch);
        } else if (!death.entity.isSilent()) {
            death.world.playSound(null, death.entity.getX(), death.entity.getY(), death.entity.getZ(),
                    sound.sound, sound.category, sound.volume, sound.pitch);
        }
    }

    private static void revive(Death death, SourceState source, double health) {
        LivingEntity entity = death.entity;
        if (entity.isRemoved() || entity.level() != death.world || !source.uuid.equals(entity.getUUID())) return;
        double maximum = entity.getMaxHealth();
        if (!Double.isFinite(health) || health <= 0 || !Double.isFinite(maximum) || maximum <= 0) {
            throw new IllegalArgumentException("INVALID_DEATH_REVIVE_HEALTH");
        }
        access(entity).meldrite$setDeathStarted(false);
        entity.deathTime = 0;
        entity.setHealth((float) Math.min(health, maximum));
    }

    private static void stopAfterCallback(Death death) {
        death.stopDeath = true;
        if (!death.entity.isRemoved() && death.entity.getHealth() > 0) {
            access(death.entity).meldrite$setDeathStarted(false);
            death.entity.deathTime = 0;
        }
    }

    private static boolean unchanged(Iterable<ItemState> states, ServerLevel world) {
        for (ItemState state : states) {
            if (!state.matches(world)) return false;
        }
        return true;
    }

    private static boolean detached(ItemEntity item, ServerLevel world) {
        return item.level() == world && !item.isRemoved()
                && !NativeEntityExtensions.state(item).meldrite$isTracked();
    }

    private static DeathSound takeSound(LivingEntity entity) {
        for (Hurt hurt = HURTS.get(); hurt != null; hurt = hurt.previous) {
            if (hurt.entity == entity) {
                hurt.soundHandled = true;
                return hurt.sound;
            }
        }
        return null;
    }

    private static boolean available(LivingEntity entity) {
        return (!(entity instanceof Player) || entity instanceof ServerPlayer) && entity.level() instanceof ServerLevel
                && !entity.isRemoved() && NativeEntityExtensions.eventsAvailable();
    }

    private static void requireThread(LivingEntity entity) {
        if (NativeLimitedRegionEntities.owner(entity) != null) {
            throw new IllegalStateException("GENERATION_ENTITY_DEATH_UNSUPPORTED");
        }
        NativeEntityExtensions.requireThread((ServerLevel) entity.level());
    }

    private static NativeDeathAccess access(LivingEntity entity) {
        if (!(entity instanceof NativeDeathAccess access)) {
            throw new IllegalStateException("DEATH_ACCESS_MIXIN_MISSING");
        }
        return access;
    }

    private static Death generating(LivingEntity entity) {
        Death death = find(entity);
        return death != null && death.phase == Phase.GENERATING ? death : null;
    }

    private static Death find(Entity entity) {
        for (Death death = DEATHS.get(); death != null; death = death.previous) {
            if (death.entity == entity) return death;
        }
        return null;
    }

    private enum Phase { STARTED, GENERATING, CALLBACK, COMMITTING, DONE }

    private static final class Death {
        final LivingEntity entity;
        final ServerLevel world;
        final Death previous;
        final List<Drop> items = new ArrayList<>();
        final IdentityHashMap<ItemEntity, Boolean> itemIdentities = new IdentityHashMap<>();
        final IdentityHashMap<ItemEntity, Drop> mergedDrops = new IdentityHashMap<>();
        final List<Experience> experience = new ArrayList<>();
        Consumer<ItemEntity> itemPublisher;
        IntUnaryOperator experienceFilter = value -> value;
        Phase phase = Phase.STARTED;
        boolean itemsVetoed;
        boolean nextExperienceVetoed;
        boolean experienceBeforeItems;
        boolean stopDeath;

        Death(LivingEntity entity, ServerLevel world, Death previous) {
            this.entity = entity;
            this.world = world;
            this.previous = previous;
            this.itemPublisher = item -> world.addFreshEntity(item);
        }
    }

    private static final class Hurt {
        final LivingEntity entity;
        final Hurt previous;
        DeathSound sound;
        boolean soundHandled;

        Hurt(LivingEntity entity, Hurt previous) {
            this.entity = entity;
            this.previous = previous;
        }
    }

    private record Drop(ItemEntity entity, Consumer<ItemEntity> publisher) { }

    private record Publication(ItemEntity entity, ItemStack stack, Consumer<ItemEntity> publisher,
                               ItemState state) { }

    private record SoundPlayback(SoundEvent sound, SoundSource category, float volume, float pitch) { }

    private record Experience(ServerLevel world, Vec3 position, int amount, boolean vetoed,
                              Operation<Void> publisher) { }

    private record DeathSound(LivingEntity entity, SoundEvent sound, SoundSource category,
                              float volume, float pitch, Operation<Void> publisher) {
        void playOriginal() {
            publisher.call(entity, sound, volume, pitch);
        }
    }

    private static final class SourceState {
        final ServerLevel world;
        final UUID uuid;
        final Vec3 position;
        final float health;
        final boolean dead;
        final int deathTime;
        final boolean tracked;
        final int id;

        SourceState(LivingEntity entity) {
            this.world = (ServerLevel) entity.level();
            this.uuid = entity.getUUID();
            this.position = entity.position();
            this.health = entity.getHealth();
            this.dead = access(entity).meldrite$isDeathStarted();
            this.deathTime = entity.deathTime;
            this.tracked = NativeEntityExtensions.state(entity).meldrite$isTracked();
            this.id = entity.getId();
        }

        boolean matches(LivingEntity entity) {
            return entity.level() == world && !entity.isRemoved() && uuid.equals(entity.getUUID())
                    && position.equals(entity.position()) && Float.compare(health, entity.getHealth()) == 0
                    && dead == access(entity).meldrite$isDeathStarted() && deathTime == entity.deathTime
                    && tracked == NativeEntityExtensions.state(entity).meldrite$isTracked() && id == entity.getId();
        }
    }

    private static final class ItemState {
        final ItemEntity entity;
        final UUID uuid;
        final Vec3 position;
        final Vec3 velocity;
        final ItemStack original;
        final ItemStack snapshot;
        final int id;

        ItemState(ItemEntity entity) {
            this.entity = entity;
            this.uuid = entity.getUUID();
            this.position = entity.position();
            this.velocity = entity.getDeltaMovement();
            this.original = entity.getItem();
            this.snapshot = original.copy();
            this.id = entity.getId();
        }

        boolean matches(ServerLevel world) {
            return detached(entity, world) && uuid.equals(entity.getUUID())
                    && position.equals(entity.position()) && velocity.equals(entity.getDeltaMovement())
                    && original == entity.getItem() && ItemStack.matches(snapshot, entity.getItem())
                    && id == entity.getId();
        }
    }
}
