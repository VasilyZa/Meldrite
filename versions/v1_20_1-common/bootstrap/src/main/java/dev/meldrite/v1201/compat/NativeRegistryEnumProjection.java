package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.animal.FrogVariant;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.bukkit.Art;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Biome;
import org.bukkit.block.banner.PatternType;
import org.bukkit.craftbukkit.v1_20_R1.CraftRegistry;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Villager;

/** Publishes native registry entries before plugins create enum collections. */
public final class NativeRegistryEnumProjection {
    private static final Projection<Sound, SoundEvent> SOUNDS = new Projection<>(Sound.class, BuiltInRegistries.SOUND_EVENT);
    private static final Projection<Attribute, net.minecraft.world.entity.ai.attributes.Attribute> ATTRIBUTES =
            new Projection<>(Attribute.class, BuiltInRegistries.ATTRIBUTE);
    private static final Projection<Villager.Profession, VillagerProfession> PROFESSIONS =
            new Projection<>(Villager.Profession.class, BuiltInRegistries.VILLAGER_PROFESSION);
    private static final Projection<Villager.Type, VillagerType> VILLAGER_TYPES =
            new Projection<>(Villager.Type.class, BuiltInRegistries.VILLAGER_TYPE);
    private static final Projection<Cat.Type, CatVariant> CAT_VARIANTS =
            new Projection<>(Cat.Type.class, BuiltInRegistries.CAT_VARIANT);
    private static final Projection<Frog.Variant, FrogVariant> FROG_VARIANTS =
            new Projection<>(Frog.Variant.class, BuiltInRegistries.FROG_VARIANT);
    private static final Projection<Art, PaintingVariant> ARTS =
            new Projection<>(Art.class, BuiltInRegistries.PAINTING_VARIANT);
    private static final Projection<org.bukkit.Fluid, net.minecraft.world.level.material.Fluid> FLUIDS =
            new Projection<>(org.bukkit.Fluid.class, BuiltInRegistries.FLUID);
    private static volatile Projection<Biome, net.minecraft.world.level.biome.Biome> biomes;
    private static Map<ResourceLocation, String> bannerPatterns;

    private NativeRegistryEnumProjection() { }

    public static synchronized void bind(MinecraftServer server) {
        for (Class<?> api : new Class<?>[]{Registry.class, Attribute.class, Villager.Profession.class, Biome.class}) {
            try {
                api.getDeclaredMethod("meldrite$nativeRegistryProjection");
            } catch (NoSuchMethodException failure) {
                throw new IllegalStateException(api.getName() + " was loaded without the native registry API transform", failure);
            }
        }
        SOUNDS.bind();
        ATTRIBUTES.bind();
        PROFESSIONS.bind();
        VILLAGER_TYPES.bind();
        CAT_VARIANTS.bind();
        FROG_VARIANTS.bind();
        ARTS.bind();
        FLUIDS.bind();
        org.bukkit.craftbukkit.v1_20_R1.CraftStatistic.bind();
        publishArtAliases();
        publishBannerPatterns();
        NativeEnchantmentTargetProjection.bind();
        NativeItemRarityProjection.bind();
        NativeCreativeCategoryProjection.bind();
        NativeSpawnCategoryProjection.bind();
        NativeFireworkShapeProjection.bind();
        NativeDisplayContextProjection.bind();
        NativeDragonPhaseProjection.bind();
        refreshBiomes(server);
    }

    /** Reloads keep enum identities while rebuilding the current native registry binding. */
    public static synchronized void refreshBiomes(MinecraftServer server) {
        var registry = Objects.requireNonNull(server, "server").registryAccess().registryOrThrow(Registries.BIOME);
        if (biomes != null) {
            var published = new HashSet<ResourceLocation>();
            for (Biome biome : Biome.values()) {
                if (biome != Biome.CUSTOM) published.add(location(biome.getKey()));
            }
            var unpublished = new TreeSet<>(registry.keySet());
            unpublished.removeAll(published);
            if (!unpublished.isEmpty()) {
                // Existing plugin EnumSet/EnumMap universes cannot grow after plugin initialization.
                throw new IllegalStateException("BIOME_ENUM_PUBLICATION_AFTER_PLUGIN_START: " + unpublished);
            }
        }
        var replacement = new Projection<>(Biome.class, registry);
        replacement.bind();
        biomes = replacement;
    }

    public static Registry<Biome> createBiomeRegistry() {
        return new Registry<>() {
            @Override public Biome get(NamespacedKey key) {
                Biome value = requireBiomes().find(location(Objects.requireNonNull(key, "key")));
                // The locked API includes CUSTOM as a sentinel even without a native registry entry.
                return value == null && key.equals(Biome.CUSTOM.getKey()) ? Biome.CUSTOM : value;
            }
            @Override public Stream<Biome> stream() {
                var projection = requireBiomes();
                Stream<Biome> values = projection.state.keys.keySet().stream().sorted().map(projection::find);
                return projection.state.keys.containsKey(location(Biome.CUSTOM.getKey()))
                        ? values : Stream.concat(values, Stream.of(Biome.CUSTOM));
            }
            @Override public Iterator<Biome> iterator() { return stream().iterator(); }
        };
    }

    /** Direct holders have no registry key and retain the API's CUSTOM sentinel semantics. */
    public static Biome biome(Holder<net.minecraft.world.level.biome.Biome> holder) {
        var key = Objects.requireNonNull(holder, "holder").unwrapKey().orElse(null);
        if (key == null) return Biome.CUSTOM;
        Biome value = requireBiomes().find(key.location());
        if (value == null) throw new IllegalArgumentException("NATIVE_BIOME_NOT_PROJECTED: " + key.location());
        return value;
    }

    public static String biomeTranslationKey(Biome biome) {
        if (biomes == null) return null;
        return Util.makeDescriptionId("biome", location(biome.getKey()));
    }

    private static Projection<Biome, net.minecraft.world.level.biome.Biome> requireBiomes() {
        var projection = biomes;
        if (projection == null) throw new IllegalStateException("NATIVE_REGISTRY_ENUM_NOT_BOUND: Biome");
        return projection;
    }

    private static ResourceLocation location(NamespacedKey key) {
        return new ResourceLocation(key.getNamespace(), key.getKey());
    }

    @SuppressWarnings("unchecked")
    private static void publishBannerPatterns() {
        var snapshot = new HashMap<ResourceLocation, String>();
        for (BannerPattern pattern : BuiltInRegistries.BANNER_PATTERN) {
            snapshot.put(BuiltInRegistries.BANNER_PATTERN.getKey(pattern), pattern.getHashname());
        }
        if (bannerPatterns != null) {
            if (!bannerPatterns.equals(snapshot)) {
                throw new IllegalStateException("NATIVE_BANNER_PATTERNS_CHANGED_AFTER_PUBLICATION");
            }
            return;
        }
        try {
            Map<String, PatternType> lookup = (Map<String, PatternType>) NativeEnumExtension.field(PatternType.class, "byString").get(null);
            var identifiers = new HashMap<>(lookup);
            var names = new HashSet<String>();
            for (PatternType pattern : PatternType.values()) names.add(pattern.name());
            var additions = new ArrayList<PatternType>();
            var constructor = MethodHandles.privateLookupIn(PatternType.class, MethodHandles.lookup()).findConstructor(PatternType.class,
                    MethodType.methodType(void.class, String.class, int.class, String.class));
            int ordinal = PatternType.values().length;
            // Native NBT and byHash identify patterns solely by hash. Shared hashes retain that same identity.
            for (BannerPattern pattern : BuiltInRegistries.BANNER_PATTERN) {
                String identifier = pattern.getHashname();
                if (identifiers.containsKey(identifier)) continue;
                ResourceLocation key = BuiltInRegistries.BANNER_PATTERN.getKey(pattern);
                String name = NativeEnumExtension.enumName(key.toString());
                if (!names.add(name)) throw new IllegalStateException("Native banner pattern enum name collision: " + key);
                PatternType value = (PatternType) constructor.invoke(name, ordinal++, identifier);
                additions.add(value);
                identifiers.put(identifier, value);
            }
            NativeEnumExtension.publish(PatternType.class, additions);
            lookup.putAll(identifiers);
            bannerPatterns = Map.copyOf(snapshot);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not publish native banner patterns", failure);
        }
    }

    /** Registry initialization may precede binding, so these views resolve entries lazily. */
    public static Registry<Sound> createSoundRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.SOUND_EVENT, (key, value) -> SOUNDS.bukkit(value));
    }

    public static Registry<Attribute> createAttributeRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.ATTRIBUTE, (key, value) -> ATTRIBUTES.bukkit(value));
    }

    public static Registry<Villager.Profession> createVillagerProfessionRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.VILLAGER_PROFESSION, (key, value) -> PROFESSIONS.bukkit(value));
    }

    public static Registry<Villager.Type> createVillagerTypeRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.VILLAGER_TYPE, (key, value) -> VILLAGER_TYPES.bukkit(value));
    }

    public static Registry<Cat.Type> createCatVariantRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.CAT_VARIANT, (key, value) -> CAT_VARIANTS.bukkit(value));
    }

    public static Registry<Frog.Variant> createFrogVariantRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.FROG_VARIANT, (key, value) -> FROG_VARIANTS.bukkit(value));
    }

    public static Registry<Art> createArtRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.PAINTING_VARIANT, (key, value) -> ARTS.bukkit(value));
    }

    public static Registry<org.bukkit.Fluid> createFluidRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.FLUID, (key, value) -> FLUIDS.bukkit(value));
    }

    public static org.bukkit.Fluid fluid(net.minecraft.world.level.material.Fluid fluid) {
        return FLUIDS.bukkit(Objects.requireNonNull(fluid, "fluid"));
    }

    public static net.minecraft.world.level.material.Fluid fluid(org.bukkit.Fluid fluid) {
        return FLUIDS.nativeValue(Objects.requireNonNull(fluid, "fluid"));
    }

    public static Art art(PaintingVariant variant) {
        return ARTS.bukkit(Objects.requireNonNull(variant, "variant"));
    }

    public static PaintingVariant art(Art art) {
        return ARTS.nativeValue(Objects.requireNonNull(art, "art"));
    }

    public static Cat.Type catVariant(CatVariant variant) {
        return CAT_VARIANTS.bukkit(Objects.requireNonNull(variant, "variant"));
    }

    public static CatVariant catVariant(Cat.Type variant) {
        return CAT_VARIANTS.nativeValue(Objects.requireNonNull(variant, "variant"));
    }

    public static Frog.Variant frogVariant(FrogVariant variant) {
        return FROG_VARIANTS.bukkit(Objects.requireNonNull(variant, "variant"));
    }

    public static FrogVariant frogVariant(Frog.Variant variant) {
        return FROG_VARIANTS.nativeValue(Objects.requireNonNull(variant, "variant"));
    }

    public static Villager.Profession profession(VillagerProfession profession) {
        return PROFESSIONS.bukkit(Objects.requireNonNull(profession, "profession"));
    }

    public static VillagerProfession profession(Villager.Profession profession) {
        return PROFESSIONS.nativeValue(Objects.requireNonNull(profession, "profession"));
    }

    public static Villager.Type villagerType(VillagerType type) {
        return VILLAGER_TYPES.bukkit(Objects.requireNonNull(type, "type"));
    }

    public static VillagerType villagerType(Villager.Type type) {
        return VILLAGER_TYPES.nativeValue(Objects.requireNonNull(type, "type"));
    }

    /** SoundEvent instances may use an existing registered location without sharing its identity. */
    public static Sound sound(SoundEvent sound) {
        return SOUNDS.find(Objects.requireNonNull(sound, "sound").getLocation());
    }

    /** Null preserves the API's original translation before the native registry is bound. */
    public static String attributeTranslationKey(Attribute attribute) {
        if (ATTRIBUTES.state == null) return null;
        return ATTRIBUTES.nativeValue(attribute).getDescriptionId();
    }

    /** Null preserves the API's original translation before native professions are bound. */
    public static String professionTranslationKey(Villager.Profession profession) {
        if (PROFESSIONS.state == null) return null;
        PROFESSIONS.nativeValue(profession);
        NamespacedKey key = profession.getKey();
        String name = key.getNamespace().equals(NamespacedKey.MINECRAFT)
                ? key.getKey() : key.getNamespace() + "." + key.getKey();
        return "entity.minecraft.villager." + name;
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    private static void publishArtAliases() {
        try {
            Map<String, Art> names = (Map<String, Art>) NativeEnumExtension.field(Art.class, "BY_NAME").get(null);
            Map<Integer, Art> ids = (Map<Integer, Art>) NativeEnumExtension.field(Art.class, "BY_ID").get(null);
            var updatedNames = new HashMap<>(names);
            var updatedIds = new HashMap<>(ids);
            for (Art art : Art.values()) {
                for (String name : new String[]{art.name().toLowerCase(Locale.ENGLISH), art.getKey().toString()}) {
                    Art previous = updatedNames.putIfAbsent(name, art);
                    if (previous != null && previous != art) {
                        throw new IllegalStateException("Duplicate native art lookup name " + name);
                    }
                }
                Art previous = updatedIds.putIfAbsent(art.getId(), art);
                if (previous != null && previous != art) {
                    throw new IllegalStateException("Duplicate native art lookup ID " + art.getId());
                }
            }
            names.putAll(updatedNames);
            ids.putAll(updatedIds);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unsupported Paper art lookup layout", failure);
        }
    }

    private record Entry<N>(ResourceLocation key, N nativeValue) { }

    private record State<E, N>(Map<E, Entry<N>> entries, Map<ResourceLocation, E> keys, Map<N, E> nativeValues) { }

    /** The locked API uses key-based constructors, with separate painting dimensions. */
    private static final class Projection<E extends Enum<E> & Keyed, N> {
        private final Class<E> type;
        private final net.minecraft.core.Registry<N> registry;
        private volatile State<E, N> state;

        private Projection(Class<E> type, net.minecraft.core.Registry<N> registry) {
            this.type = type;
            this.registry = registry;
        }

        private synchronized void bind() {
            State<E, N> current = state;
            if (current != null) {
                if (current.nativeValues.size() != registry.size()) {
                    throw new IllegalStateException("Native " + type.getSimpleName() + " registry changed after enum publication");
                }
                current.entries.values().forEach(this::requireIdentity);
                return;
            }
            E[] original = type.getEnumConstants();
            var existing = new HashMap<ResourceLocation, E>();
            var names = new HashSet<String>();
            for (E value : original) {
                names.add(value.name());
                if (value == Biome.CUSTOM) continue;
                NamespacedKey key = value.getKey();
                ResourceLocation id = new ResourceLocation(key.getNamespace(), key.getKey());
                if (existing.put(id, value) != null) {
                    throw new IllegalStateException("Duplicate Bukkit " + type.getSimpleName() + " key " + id);
                }
            }
            var entries = new IdentityHashMap<E, Entry<N>>();
            var nativeValues = new IdentityHashMap<N, E>();
            var keys = new HashMap<ResourceLocation, E>();
            var additions = new ArrayList<E>();
            MethodHandle constructor = constructor();
            int ordinal = original.length;
            for (ResourceLocation key : new TreeSet<>(registry.keySet())) {
                N nativeValue = registry.getOptional(key).orElseThrow(() ->
                        new IllegalStateException("Native " + type.getSimpleName() + " disappeared during publication: " + key));
                E value = existing.remove(key);
                if (value == null) {
                    String name = NativeEnumExtension.enumName(key.toString());
                    if (!names.add(name)) {
                        throw new IllegalStateException("Native " + type.getSimpleName() + " enum name collision: " + key);
                    }
                    value = create(constructor, name, ordinal++, key, nativeValue);
                    additions.add(value);
                }
                if (value instanceof Art art && nativeValue instanceof PaintingVariant variant) {
                    bindArtDimensions(art, variant);
                }
                if (nativeValues.put(nativeValue, value) != null) {
                    throw new IllegalStateException("Native " + type.getSimpleName() + " has multiple registry keys: " + key);
                }
                entries.put(value, new Entry<>(key, nativeValue));
                keys.put(key, value);
            }
            if (!existing.isEmpty() && !type.equals(Biome.class)) {
                throw new IllegalStateException("Bukkit " + type.getSimpleName() + " values have no native registry identity: " + existing.keySet());
            }
            State<E, N> published = new State<>(Collections.unmodifiableMap(entries), Map.copyOf(keys),
                    Collections.unmodifiableMap(nativeValues));
            NativeEnumExtension.publish(type, additions);
            state = published;
        }

        private E bukkit(N nativeValue) {
            State<E, N> current = requireState();
            E value = current.nativeValues.get(nativeValue);
            if (value == null) {
                throw new IllegalArgumentException("NATIVE_REGISTRY_VALUE_NOT_PROJECTED: " + type.getSimpleName());
            }
            requireIdentity(current.entries.get(value));
            return value;
        }

        private E find(ResourceLocation key) {
            State<E, N> current = requireState();
            E value = current.keys.get(key);
            if (value != null) requireIdentity(current.entries.get(value));
            return value;
        }

        private N nativeValue(E value) {
            Entry<N> entry = requireState().entries.get(Objects.requireNonNull(value, "value"));
            if (entry == null) {
                throw new IllegalArgumentException("BUKKIT_ENUM_HAS_NO_NATIVE_IDENTITY: " + type.getSimpleName() + "." + value.name());
            }
            requireIdentity(entry);
            return entry.nativeValue;
        }

        private State<E, N> requireState() {
            State<E, N> current = state;
            if (current == null) {
                throw new IllegalStateException("NATIVE_REGISTRY_ENUM_NOT_BOUND: " + type.getSimpleName());
            }
            return current;
        }

        private void requireIdentity(Entry<N> entry) {
            if (registry.getOptional(entry.key).orElse(null) != entry.nativeValue) {
                throw new IllegalStateException("Native " + type.getSimpleName() + " identity changed after enum publication: " + entry.key);
            }
        }

        private MethodHandle constructor() {
            try {
                if (type.equals(Art.class)) {
                    return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findConstructor(type,
                            MethodType.methodType(void.class, String.class, int.class, int.class, int.class, int.class));
                }
                boolean keyPath = type.equals(Sound.class) || type.equals(Attribute.class);
                MethodType signature = keyPath ? MethodType.methodType(void.class, String.class, int.class, String.class)
                        : MethodType.methodType(void.class, String.class, int.class);
                MethodHandle constructor = MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findConstructor(type, signature);
                return keyPath ? constructor : MethodHandles.dropArguments(constructor, 2, String.class);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Unsupported Paper " + type.getSimpleName() + " constructor", failure);
            }
        }

        private E create(MethodHandle constructor, String name, int ordinal, ResourceLocation key, N nativeValue) {
            try {
                E value;
                if (nativeValue instanceof PaintingVariant variant && type.equals(Art.class)) {
                    value = type.cast(constructor.invoke(name, ordinal, ordinal,
                            paintingBlocks(variant.getWidth()), paintingBlocks(variant.getHeight())));
                } else {
                    value = type.cast(constructor.invoke(name, ordinal, key.getPath()));
                }
                NativeEnumExtension.field(type, "key").set(value, new NamespacedKey(key.getNamespace(), key.getPath()));
                return value;
            } catch (Throwable failure) {
                throw new IllegalStateException("Could not construct native " + type.getSimpleName() + " " + key, failure);
            }
        }
    }

    private static void bindArtDimensions(Art art, PaintingVariant variant) {
        try {
            NativeEnumExtension.field(Art.class, "width").setInt(art, paintingBlocks(variant.getWidth()));
            NativeEnumExtension.field(Art.class, "height").setInt(art, paintingBlocks(variant.getHeight()));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unsupported Paper art dimensions layout", failure);
        }
    }

    /** Native sizes are pixels, while Art exposes the number of covered blocks. */
    private static int paintingBlocks(int pixels) {
        if (pixels <= 0) throw new IllegalArgumentException("Painting size must be positive: " + pixels);
        return 1 + (pixels - 1) / 16;
    }
}
