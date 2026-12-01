package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import org.bukkit.entity.EnderDragon.Phase;

/** Publishes registered dragon phases before plugins retain enum universes. */
public final class NativeDragonPhaseProjection {
    private static final Map<EnderDragonPhase<?>, Phase> VANILLA = Map.ofEntries(
            Map.entry(EnderDragonPhase.HOLDING_PATTERN, Phase.CIRCLING),
            Map.entry(EnderDragonPhase.STRAFE_PLAYER, Phase.STRAFING),
            Map.entry(EnderDragonPhase.LANDING_APPROACH, Phase.FLY_TO_PORTAL),
            Map.entry(EnderDragonPhase.LANDING, Phase.LAND_ON_PORTAL),
            Map.entry(EnderDragonPhase.TAKEOFF, Phase.LEAVE_PORTAL),
            Map.entry(EnderDragonPhase.SITTING_FLAMING, Phase.BREATH_ATTACK),
            Map.entry(EnderDragonPhase.SITTING_SCANNING, Phase.SEARCH_FOR_BREATH_ATTACK_TARGET),
            Map.entry(EnderDragonPhase.SITTING_ATTACKING, Phase.ROAR_BEFORE_ATTACK),
            Map.entry(EnderDragonPhase.CHARGING_PLAYER, Phase.CHARGE_PLAYER),
            Map.entry(EnderDragonPhase.DYING, Phase.DYING),
            Map.entry(EnderDragonPhase.HOVERING, Phase.HOVER));
    private static final Set<EnderDragonPhase<?>> UNPUBLISHED = ConcurrentHashMap.newKeySet();
    private static volatile State state;

    private NativeDragonPhaseProjection() { }

    public static synchronized void bind() {
        if (state != null) {
            for (int id = 0; id < EnderDragonPhase.getCount(); id++) find(EnderDragonPhase.getById(id));
            return;
        }
        var nativeToApi = new IdentityHashMap<EnderDragonPhase<?>, Phase>();
        var apiToNative = new IdentityHashMap<Phase, EnderDragonPhase<?>>();
        var names = new HashSet<String>();
        for (Phase phase : Phase.values()) names.add(phase.name());
        var additions = new ArrayList<Phase>();
        try {
            var constructor = MethodHandles.privateLookupIn(Phase.class, MethodHandles.lookup())
                    .findConstructor(Phase.class, MethodType.methodType(void.class, String.class, int.class));
            for (int id = 0; id < EnderDragonPhase.getCount(); id++) {
                EnderDragonPhase<?> nativePhase = EnderDragonPhase.getById(id);
                if (nativePhase.getId() != id) throw new IllegalStateException("DRAGON_PHASE_IDENTITY_MISMATCH: " + id);
                Phase phase = VANILLA.get(nativePhase);
                if (phase == null) {
                    String name = NativeEnumExtension.enumName("dragon_phase:" + nativePhase);
                    if (!names.add(name)) throw new IllegalStateException("NATIVE_DRAGON_PHASE_NAME_COLLISION: " + nativePhase);
                    phase = (Phase) constructor.invoke(name, Phase.values().length + additions.size());
                    additions.add(phase);
                }
                nativeToApi.put(nativePhase, phase);
                apiToNative.put(phase, nativePhase);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native dragon phases", failure);
        }
        if (!nativeToApi.keySet().containsAll(VANILLA.keySet())) {
            throw new IllegalStateException("VANILLA_DRAGON_PHASE_IDENTITY_MISSING");
        }
        NativeEnumExtension.publish(Phase.class, additions);
        state = new State(Collections.unmodifiableMap(nativeToApi), Collections.unmodifiableMap(apiToNative));
    }

    /** A phase registered after plugin initialization has no safe Bukkit enum identity. */
    public static Phase find(EnderDragonPhase<?> phase) {
        Objects.requireNonNull(phase, "phase");
        State current = state;
        Phase projected = current == null ? VANILLA.get(phase) : current.nativeToApi.get(phase);
        if (projected == null && UNPUBLISHED.add(phase)) {
            java.util.logging.Logger.getLogger("Meldrite").warning("DRAGON_PHASE_PUBLICATION_AFTER_PLUGIN_START: "
                    + phase + "; native phase transitions remain available, Bukkit phase events require a published identity");
        }
        return projected;
    }

    public static Phase bukkit(EnderDragonPhase<?> phase) {
        Phase projected = find(phase);
        if (projected == null) throw new IllegalStateException("BUKKIT_DRAGON_PHASE_IDENTITY_UNAVAILABLE: " + phase);
        return projected;
    }

    public static EnderDragonPhase<?> nativePhase(Phase phase) {
        if (phase == null) throw new IllegalArgumentException("Dragon phase cannot be null");
        State current = state;
        if (current != null) {
            EnderDragonPhase<?> nativePhase = current.apiToNative.get(phase);
            if (nativePhase != null) return nativePhase;
        } else {
            for (var entry : VANILLA.entrySet()) {
                if (entry.getValue() == phase) return entry.getKey();
            }
        }
        throw new IllegalArgumentException("BUKKIT_DRAGON_PHASE_HAS_NO_NATIVE_IDENTITY: " + phase);
    }

    private record State(Map<EnderDragonPhase<?>, Phase> nativeToApi,
                         Map<Phase, EnderDragonPhase<?>> apiToNative) { }
}
