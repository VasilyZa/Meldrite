package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.paper.bootstrap.ProfileBootstrap;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.players.PlayerList;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.plugin.PluginManager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.NamespacedKey;
import org.bukkit.help.HelpMap;
import org.bukkit.craftbukkit.help.SimpleHelpMap;
import org.bukkit.craftbukkit.util.ForwardLogHandler;

/** CraftBukkit's native server ABI and the profile's Bukkit services share one server. */
public class CraftServer extends org.bukkit.craftbukkit.CraftServerBase {
    private final DedicatedServer console;
    private dev.meldrite.v1201.compat.NativeWorldLifecycle worldLifecycle;
    // Fabric creates this facade before the native player manager. The native
    // setPlayerManager hook publishes the actual manager once setup reaches it.
    protected volatile DedicatedPlayerList playerList;
    // Publish both views together so reads retain the same Bukkit session through respawn.
    private record PlayerRoster(Map<UUID, Player> byUuid, List<Player> ordered) {
        private PlayerRoster(Map<UUID, Player> players) {
            this(Collections.unmodifiableMap(players), List.copyOf(players.values()));
        }
    }
    private volatile PlayerRoster onlinePlayers = new PlayerRoster(Map.of());
    /** CraftBukkit's reflective command ABI owns the same map used by the profile. */
    private final org.bukkit.craftbukkit.command.CraftCommandMap commandMap = new org.bukkit.craftbukkit.command.CraftCommandMap(this);
    private final java.util.Map<java.util.UUID, CraftOfflinePlayer> offlinePlayers = new java.util.HashMap<>();
    /** Live reflective world index. Native lifecycle callbacks own registration. */
    private final java.util.Map<String, org.bukkit.World> worlds = java.util.Collections.unmodifiableMap(
            new java.util.AbstractMap<>() {
                @Override public org.bukkit.World get(Object name) {
                    return name instanceof String key ? facadeContext().worldByName(key) : null;
                }
                @Override public java.util.Set<Entry<String, org.bukkit.World>> entrySet() {
                    var snapshot = new java.util.LinkedHashMap<String, org.bukkit.World>();
                    for (org.bukkit.World world : facadeContext().worlds()) {
                        String key = world.getName().toLowerCase(java.util.Locale.ROOT);
                        if (snapshot.putIfAbsent(key, world) != null) {
                            throw new IllegalStateException("AMBIGUOUS_WORLD_NAME: " + key);
                        }
                    }
                    return java.util.Collections.unmodifiableMap(snapshot).entrySet();
                }
            });
    private final SimpleHelpMap helpMap;
    private final org.bukkit.craftbukkit.command.BukkitCommandTree bukkitCommandTree = new org.bukkit.craftbukkit.command.BukkitCommandTree();
    /** Leaf/Paper-compatible manager exposed to Paper plugins and reflective tooling. */
    public final io.papermc.paper.plugin.manager.PaperPluginManagerImpl paperPluginManager;
    private final org.bukkit.plugin.SimplePluginManager pluginManager;
    public CraftServer(FacadeContext context, ProfileBootstrap runtime, DedicatedServer console) {
        super(context, runtime);
        this.console = java.util.Objects.requireNonNull(console);
        meldrite$bindPlayerList(console.getPlayerList());
        this.pluginManager = new org.bukkit.plugin.SimplePluginManager(this, commandMap);
        this.paperPluginManager = new io.papermc.paper.plugin.manager.PaperPluginManagerImpl(
                this, commandMap, super.getPluginManager(), pluginManager);
        this.pluginManager.paperPluginManager = paperPluginManager;
        this.helpMap = new SimpleHelpMap(this);
        commandMap.synchronizeNativeCommands(console.getCommands(), bukkitCommandTree::isBukkitOrigin);
    }
    public DedicatedServer getServer() { return console; }
    @Override protected void logConsoleChat(String message) {
        ForwardLogHandler.logChat(getLogger(), message);
    }
    public void bindWorldLifecycle(dev.meldrite.v1201.compat.NativeWorldLifecycle lifecycle) {
        if (worldLifecycle != null) throw new IllegalStateException("WORLD_LIFECYCLE_ALREADY_BOUND");
        worldLifecycle = java.util.Objects.requireNonNull(lifecycle, "lifecycle");
    }
    private dev.meldrite.v1201.compat.NativeWorldLifecycle worldLifecycle() {
        if (worldLifecycle == null) throw new IllegalStateException("WORLD_LIFECYCLE_BEFORE_BINDING");
        return worldLifecycle;
    }
    @Override public CraftWorld createWorld(org.bukkit.WorldCreator creator) { return worldLifecycle().create(creator); }
    @Override public boolean unloadWorld(String name, boolean save) { return unloadWorld(getWorld(name), save); }
    @Override public boolean unloadWorld(org.bukkit.World world, boolean save) { return worldLifecycle().unload(world, save); }
    @Override public HelpMap getHelpMap() { return helpMap; }
    public void refreshHelpMap() { helpMap.initializeGeneralTopics(); helpMap.initializeCommands(); }
    @Override public CraftWorldBorder createWorldBorder() { return new CraftWorldBorder(new net.minecraft.world.level.border.WorldBorder()); }
    @Override public org.bukkit.advancement.Advancement getAdvancement(NamespacedKey key) {
        var advancement = console.getAdvancements().getAdvancement(org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.toMinecraft(java.util.Objects.requireNonNull(key)));
        return advancement == null ? null : new org.bukkit.craftbukkit.v1_20_R1.advancement.CraftAdvancement(advancement);
    }
    @Override public org.bukkit.loot.LootTable getLootTable(NamespacedKey key) {
        java.util.Objects.requireNonNull(key, "key");
        var identifier = org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.toMinecraft(key);
        var table = console.getLootData().getElement(new net.minecraft.world.level.storage.loot.LootDataId<>(
                net.minecraft.world.level.storage.loot.LootDataType.TABLE, identifier));
        return table == null ? null : new org.bukkit.craftbukkit.v1_20_R1.CraftLootTable(key, table);
    }
    @Override public java.util.Iterator<org.bukkit.advancement.Advancement> advancementIterator() {
        return console.getAdvancements().getAllAdvancements().stream().map(advancement -> (org.bukkit.advancement.Advancement) new org.bukkit.craftbukkit.v1_20_R1.advancement.CraftAdvancement(advancement)).toList().iterator();
    }
    @Override public org.bukkit.packs.DataPackManager getDataPackManager() { return new org.bukkit.craftbukkit.v1_20_R1.packs.CraftDataPackManager(console.getPackRepository()); }
    @Override public org.bukkit.potion.PotionBrewer getPotionBrewer() { return new org.bukkit.craftbukkit.v1_20_R1.potion.CraftPotionBrewer(); }
    @Override public org.bukkit.structure.StructureManager getStructureManager() { return new org.bukkit.craftbukkit.v1_20_R1.structure.CraftStructureManager(console.getStructureManager()); }
    @Override public org.bukkit.boss.BossBar createBossBar(String title, org.bukkit.boss.BarColor color, org.bukkit.boss.BarStyle style, org.bukkit.boss.BarFlag... flags) {
        if (!console.isSameThread()) throw new IllegalStateException("ASYNC_BOSS_BAR_WRITE");
        return new org.bukkit.craftbukkit.v1_20_R1.boss.CraftBossBar(title, color, style, flags);
    }
    private net.minecraft.resources.ResourceLocation bossBarId(NamespacedKey key) {
        java.util.Objects.requireNonNull(key, "key");
        return new net.minecraft.resources.ResourceLocation(key.getNamespace(), key.getKey());
    }
    @Override public org.bukkit.boss.KeyedBossBar createBossBar(NamespacedKey key, String title, org.bukkit.boss.BarColor color, org.bukkit.boss.BarStyle style, org.bukkit.boss.BarFlag... flags) {
        if (!console.isSameThread()) throw new IllegalStateException("ASYNC_BOSS_BAR_WRITE");
        var id = bossBarId(key);
        java.util.Objects.requireNonNull(color, "color"); java.util.Objects.requireNonNull(style, "style"); java.util.Objects.requireNonNull(flags, "flags");
        var bar = new org.bukkit.craftbukkit.v1_20_R1.boss.CraftKeyedBossbar(console.getCustomBossEvents().create(id, org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(title, true)[0]));
        bar.setColor(color); bar.setStyle(style);
        for (var flag : flags) if (flag != null) bar.addFlag(flag);
        return bar;
    }
    @Override public org.bukkit.boss.KeyedBossBar getBossBar(NamespacedKey key) {
        var bar = console.getCustomBossEvents().get(bossBarId(key));
        return bar == null ? null : new org.bukkit.craftbukkit.v1_20_R1.boss.CraftKeyedBossbar(bar);
    }
    @Override public java.util.Iterator<org.bukkit.boss.KeyedBossBar> getBossBars() {
        return console.getCustomBossEvents().getEvents().stream().map(bar -> (org.bukkit.boss.KeyedBossBar) new org.bukkit.craftbukkit.v1_20_R1.boss.CraftKeyedBossbar(bar)).toList().iterator();
    }
    @Override public boolean removeBossBar(NamespacedKey key) {
        if (!console.isSameThread()) throw new IllegalStateException("ASYNC_BOSS_BAR_WRITE");
        var bar = console.getCustomBossEvents().get(bossBarId(key));
        if (bar == null) return false;
        bar.removeAllPlayers(); console.getCustomBossEvents().remove(bar); return true;
    }
    /** Mirrors the native setter, including the real uninitialized/cleared state. */
    public void meldrite$bindPlayerList(PlayerList manager) {
        if (manager != console.getPlayerList()) throw new IllegalStateException("CRAFT_SERVER_PLAYER_MANAGER_MISMATCH");
        if (manager != null && !(manager instanceof DedicatedPlayerList)) {
            throw new IllegalStateException("CRAFT_SERVER_REQUIRES_DEDICATED_PLAYER_MANAGER");
        }
        if (playerList == manager) return;
        var roster = new LinkedHashMap<UUID, Player>();
        if (manager != null) {
            for (var player : manager.getPlayers()) {
                roster.put(player.getUUID(), (Player) NativeEntityExtensions.bukkit(player));
            }
        }
        playerList = (DedicatedPlayerList) manager;
        onlinePlayers = new PlayerRoster(roster);
    }
    /** Null only while native setup has not installed a player manager, or after its explicit removal. */
    public DedicatedPlayerList getHandle() {
        DedicatedPlayerList current = playerList;
        if (current != console.getPlayerList()) throw new IllegalStateException("CRAFT_SERVER_PLAYER_MANAGER_MISMATCH");
        return current;
    }
    /** Called after a native UUID entry changes. Readers never project an entity on a plugin worker. */
    public void meldrite$publishPlayer(PlayerList manager, UUID uuid) {
        requireServerThread();
        if (manager != getHandle()) return;
        var player = manager.getPlayer(uuid);
        var roster = new LinkedHashMap<>(onlinePlayers.byUuid());
        // Vanilla also moves a respawned player to the end of its ordered list.
        roster.remove(uuid);
        if (player != null) roster.put(uuid, (Player) NativeEntityExtensions.bukkit(player));
        onlinePlayers = new PlayerRoster(roster);
    }
    @Override public Player getPlayer(UUID uuid) {
        return onlinePlayers.byUuid().get(java.util.Objects.requireNonNull(uuid, "uuid"));
    }
    @Override public Player getPlayerExact(String name) {
        java.util.Objects.requireNonNull(name, "name");
        for (var player : onlinePlayers.ordered()) if (player.getName().equalsIgnoreCase(name)) return player;
        return null;
    }
    @Override public Player getPlayer(String name) {
        java.util.Objects.requireNonNull(name, "name");
        Player closest = null; int delta = Integer.MAX_VALUE;
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        for (var player : onlinePlayers.ordered()) {
            String candidate = player.getName();
            if (candidate.equalsIgnoreCase(name)) return player;
            if (candidate.toLowerCase(java.util.Locale.ROOT).startsWith(lower) && candidate.length() - name.length() < delta) { closest = player; delta = candidate.length() - name.length(); }
        }
        return closest;
    }
    @Override public java.util.Collection<? extends Player> getOnlinePlayers() {
        return onlinePlayers.ordered();
    }
    @Override public org.bukkit.OfflinePlayer getOfflinePlayer(java.util.UUID uuid) {
        java.util.Objects.requireNonNull(uuid, "uuid");
        var online = getPlayer(uuid); if (online != null) { synchronized (offlinePlayers) { offlinePlayers.remove(uuid); } return online; }
        synchronized (offlinePlayers) { return offlinePlayers.computeIfAbsent(uuid, id -> new CraftOfflinePlayer(this, console.getProfileCache().get(id).orElseGet(() -> new com.mojang.authlib.GameProfile(id, null)))); }
    }
    @Override public org.bukkit.OfflinePlayer getOfflinePlayer(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Player name required");
        var online = getPlayerExact(name); if (online != null) return online;
        var profile = getOnlineMode() ? console.getProfileCache().get(name).orElse(null) : null;
        if (profile == null) profile = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)), name);
        return getOfflinePlayer(profile);
    }
    public org.bukkit.OfflinePlayer getOfflinePlayer(com.mojang.authlib.GameProfile profile) {
        synchronized (offlinePlayers) { var result = new CraftOfflinePlayer(this, profile); offlinePlayers.put(profile.getId(), result); return result; }
    }
    @Override public org.bukkit.OfflinePlayer getOfflinePlayerIfCached(String name) {
        if (name == null || name.isEmpty()) throw new IllegalArgumentException("Player name required");
        var online = getPlayerExact(name); if (online != null) return online;
        var entry = ((dev.meldrite.v1201.hook.UserCachePaperAccessMixin) console.getProfileCache()).meldrite$profilesByName().get(name.toLowerCase(java.util.Locale.ROOT));
        if (entry == null) return null;
        var profile = ((dev.meldrite.v1201.hook.UserCacheEntryPaperAccessMixin) entry).meldrite$profile();
        return getOfflinePlayer(profile);
    }
    @Override public org.bukkit.OfflinePlayer[] getOfflinePlayers() {
        var result = new java.util.LinkedHashMap<java.util.UUID, org.bukkit.OfflinePlayer>();
        var folder = console.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR);
        if (java.nio.file.Files.isDirectory(folder)) try (var files = java.nio.file.Files.list(folder)) {
            for (var path : files.filter(file -> file.getFileName().toString().endsWith(".dat")).toList()) {
                var name = path.getFileName().toString();
                try { var uuid = java.util.UUID.fromString(name.substring(0, name.length() - 4)); result.put(uuid, getOfflinePlayer(uuid)); }
                catch (IllegalArgumentException ignored) { /* Non-player files are not UUID records. */ }
            }
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot enumerate player data", failure); }
        for (var player : getOnlinePlayers()) result.put(player.getUniqueId(), player);
        return result.values().toArray(org.bukkit.OfflinePlayer[]::new);
    }
    private org.bukkit.ban.IpBanList ipBanList() {
        return new org.bukkit.craftbukkit.v1_20_R1.ban.CraftIpBanList(getHandle().getIpBans());
    }
    private org.bukkit.ban.ProfileBanList profileBanList() {
        return new org.bukkit.craftbukkit.v1_20_R1.ban.CraftProfileBanList(this, getHandle().getBans());
    }
    @Override @SuppressWarnings("unchecked") public <T extends org.bukkit.BanList<?>> T getBanList(org.bukkit.BanList.Type type) {
        java.util.Objects.requireNonNull(type, "type");
        return (T) (type == org.bukkit.BanList.Type.IP ? ipBanList() : profileBanList());
    }
    @Override public java.util.Set<org.bukkit.OfflinePlayer> getBannedPlayers() {
        java.util.Set<org.bukkit.OfflinePlayer> result = new java.util.LinkedHashSet<>();
        for (String name : getHandle().getBans().getUserList()) result.add(getOfflinePlayer(name));
        return result;
    }
    @Override public java.util.Set<String> getIPBans() {
        return new java.util.LinkedHashSet<>(java.util.Arrays.asList(getHandle().getIpBans().getUserList()));
    }
    @Override public void banIP(String address) {
        java.util.Objects.requireNonNull(address, "address");
        requireServerThread();
        getHandle().getIpBans().add(new net.minecraft.server.players.IpBanListEntry(address));
    }
    @Override public void banIP(java.net.InetAddress address) {
        java.util.Objects.requireNonNull(address, "address");
        banIP(com.google.common.net.InetAddresses.toAddrString(address));
    }
    @Override public void unbanIP(String address) {
        java.util.Objects.requireNonNull(address, "address");
        requireServerThread();
        getHandle().getIpBans().remove(address);
    }
    @Override public void unbanIP(java.net.InetAddress address) {
        java.util.Objects.requireNonNull(address, "address");
        unbanIP(com.google.common.net.InetAddresses.toAddrString(address));
    }
    @Override public java.util.Set<org.bukkit.OfflinePlayer> getOperators() {
        java.util.Set<org.bukkit.OfflinePlayer> result = new java.util.LinkedHashSet<>();
        for (String name : getHandle().getOpNames()) result.add(getOfflinePlayer(name));
        return result;
    }
    @Override public java.util.Set<org.bukkit.OfflinePlayer> getWhitelistedPlayers() {
        java.util.Set<org.bukkit.OfflinePlayer> result = new java.util.LinkedHashSet<>();
        for (String name : getHandle().getWhiteListNames()) result.add(getOfflinePlayer(name));
        return result;
    }
    @Override public void reloadWhitelist() { getHandle().reloadWhiteList(); }
    @Override public java.util.UUID getPlayerUniqueId(String name) {
        if (name == null || name.isBlank()) return null;
        var online = getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        var cached = getOfflinePlayerIfCached(name);
        return cached == null ? getOfflinePlayer(name).getUniqueId() : cached.getUniqueId();
    }
    @Override public java.util.List<org.bukkit.entity.Player> matchPlayer(String name) {
        if (name == null) return java.util.List.of();
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return getOnlinePlayers().stream().filter(player -> player.getName().toLowerCase(java.util.Locale.ROOT).startsWith(lower)).map(player -> (org.bukkit.entity.Player) player).toList();
    }
    private void requireServerThread() {
        if (!console.isSameThread()) throw new IllegalStateException("ASYNC_SERVER_WRITE");
    }
    private static org.bukkit.GameMode gameMode(net.minecraft.world.level.GameType mode) {
        return mode == null ? null : org.bukkit.GameMode.getByValue(mode.getId());
    }
    @Override public org.bukkit.craftbukkit.v1_20_R1.scoreboard.CraftScoreboardManager getScoreboardManager() {
        return dev.meldrite.v1201.compat.NativeScoreboardBinding.current(console);
    }
    @Override public org.bukkit.entity.Entity getEntity(java.util.UUID uuid) {
        java.util.Objects.requireNonNull(uuid, "uuid");
        for (var world : console.getAllLevels()) {
            var entity = world.getEntity(uuid);
            if (entity != null) return dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity);
        }
        return null;
    }
    @Override public java.util.List<org.bukkit.entity.Entity> selectEntities(org.bukkit.command.CommandSender sender, String selector) {
        if (sender == null || selector == null) throw new IllegalArgumentException("Sender and selector are required");
        var reader = new com.mojang.brigadier.StringReader(selector);
        try {
            var parsed = new net.minecraft.commands.arguments.selector.EntitySelectorParser(reader).parse();
            if (reader.canRead()) throw new IllegalArgumentException("Spurious trailing data in selector: " + selector);
            var source = sender instanceof org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity entity
                    ? entity.getHandle().createCommandSourceStack()
                    : org.bukkit.craftbukkit.command.VanillaCommandWrapper.getListener(sender);
            // Bukkit's selector API accepts selectors independently of command permission levels.
            return parsed.findEntities(source.withPermission(4)).stream().map(dev.meldrite.v1201.compat.NativeEntityExtensions::bukkit)
                    .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            throw new IllegalArgumentException("Could not parse selector: " + selector, failure);
        }
    }
    @Override public double[] getTPS() {
        long[] samples = console.tickTimes;
        long total = 0L; int count = 0;
        for (long sample : samples) if (sample > 0L) { total += sample; count++; }
        if (count == 0) return new double[]{0.0, 0.0, 0.0};
        double millis = (total / (double) count) / 1_000_000.0;
        double tps = millis <= 0.0 ? 0.0 : Math.min(20.0, 1000.0 / millis);
        return new double[]{tps, tps, tps};
    }
    @Override public long[] getTickTimes() { return java.util.Arrays.copyOf(console.tickTimes, console.tickTimes.length); }
    @Override public void savePlayers() {
        requireServerThread();
        getHandle().saveAll();
    }
    @Override public java.io.File getWorldContainer() { return console.getServerDirectory(); }
    @Override public java.util.List<org.bukkit.World> getWorlds() { return facadeContext().worlds(); }
    @Override public org.bukkit.World getWorld(String name) { return name == null ? null : facadeContext().worldByName(name); }
    @Override public org.bukkit.World getWorld(java.util.UUID uid) { return uid == null ? null : facadeContext().worldByUid(uid); }
    @Override public org.bukkit.World getWorld(org.bukkit.NamespacedKey key) { return key == null ? null : facadeContext().worldByKey(key); }
    @Override public org.bukkit.UnsafeValues getUnsafe() { return org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers.INSTANCE; }
    @Override public <T extends org.bukkit.Keyed> org.bukkit.Tag<T> getTag(String registry, org.bukkit.NamespacedKey key, Class<T> type) {
        return dev.meldrite.v1201.compat.NativeTags.get(registry, key, type);
    }
    @Override public <T extends org.bukkit.Keyed> Iterable<org.bukkit.Tag<T>> getTags(String registry, Class<T> type) {
        return dev.meldrite.v1201.compat.NativeTags.all(registry, type);
    }
    @Override public int getMaxPlayers() { return getHandle().getMaxPlayers(); }
    @Override public void setMaxPlayers(int maxPlayers) {
        if (maxPlayers < 0) throw new IllegalArgumentException("maxPlayers must be >= 0");
        getHandle().maxPlayers = maxPlayers;
    }
    @Override public int getPort() { return console.getPort(); }
    @Override public String getIp() { return console.getLocalIp(); }
    private dev.meldrite.paper.configuration.ServerConfiguration configuration() {
        return dev.meldrite.paper.configuration.ServerConfiguration.current();
    }
    @Override public String getUpdateFolder() {
        return configuration().spigot().getString("settings.update-folder", "update");
    }
    @Override public java.io.File getUpdateFolderFile() {
        return new java.io.File(getPluginsFolder(), getUpdateFolder());
    }
    @Override public long getConnectionThrottle() {
        if (org.spigotmc.SpigotConfig.bungee) return -1L;
        return configuration().bukkit().getLong("settings.connection-throttle", -1L);
    }
    @Override public int getViewDistance() { return console.getProperties().viewDistance; }
    @Override public int getSimulationDistance() { return console.getProperties().simulationDistance; }
    @Override public int getMaxWorldSize() { return console.getProperties().maxWorldSize; }
    @Override public int getSpawnRadius() { return console.getSpawnProtectionRadius(); }
    private net.minecraft.server.level.ServerLevel overworld() {
        var world = console.overworld();
        if (world == null) throw new IllegalStateException("WORLD_NOT_READY");
        return world;
    }
    @Override public int getSpawnLimit(org.bukkit.entity.SpawnCategory category) {
        return dev.meldrite.v1201.compat.NativeWorldSettings.getDefaultSpawnLimit(category);
    }
    @Override public int getMonsterSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.MONSTER); }
    @Override public int getAnimalSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.ANIMAL); }
    @Override public int getWaterAnimalSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_ANIMAL); }
    @Override public int getWaterAmbientSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_AMBIENT); }
    @Override public int getWaterUndergroundCreatureSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.WATER_UNDERGROUND_CREATURE); }
    @Override public int getAmbientSpawnLimit() { return getSpawnLimit(org.bukkit.entity.SpawnCategory.AMBIENT); }
    @Override public int getTicksPerSpawns(org.bukkit.entity.SpawnCategory category) {
        return Math.toIntExact(dev.meldrite.v1201.compat.NativeWorldSettings.getDefaultTicksPerSpawns(category));
    }
    @Override public int getTicksPerAnimalSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.ANIMAL); }
    @Override public int getTicksPerMonsterSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.MONSTER); }
    @Override public int getTicksPerWaterSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_ANIMAL); }
    @Override public int getTicksPerWaterAmbientSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_AMBIENT); }
    @Override public int getTicksPerWaterUndergroundCreatureSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.WATER_UNDERGROUND_CREATURE); }
    @Override public int getTicksPerAmbientSpawns() { return getTicksPerSpawns(org.bukkit.entity.SpawnCategory.AMBIENT); }
    @Override public String getWorldType() { return console.getProperties().worldOptions.isOldCustomizedWorld() ? "CUSTOMIZED" : "NORMAL"; }
    @Override public java.util.List<String> getInitialEnabledPacks() { return console.getProperties().initialDataPackConfiguration.getEnabled(); }
    @Override public java.util.List<String> getInitialDisabledPacks() { return console.getProperties().initialDataPackConfiguration.getDisabled(); }
    @Override public String getResourcePack() { return console.getServerResourcePack().map(net.minecraft.server.MinecraftServer.ServerResourcePackInfo::url).orElse(""); }
    @Override public String getResourcePackHash() { return console.getServerResourcePack().map(net.minecraft.server.MinecraftServer.ServerResourcePackInfo::hash).orElse(""); }
    @Override public String getResourcePackPrompt() { return console.getServerResourcePack().map(value -> value.prompt() == null ? null : value.prompt().getString()).orElse(null); }
    @Override public boolean isResourcePackRequired() { return console.getServerResourcePack().map(net.minecraft.server.MinecraftServer.ServerResourcePackInfo::isRequired).orElse(false); }
    @Override public int getMaxChainedNeighborUpdates() { return console.getMaxChainedNeighborUpdates(); }
    @Override public boolean isEnforcingSecureProfiles() { return console.enforceSecureProfile(); }
    @Override public boolean getHideOnlinePlayers() { return console.hidesOnlinePlayers(); }
    @Override public int getCurrentTick() { return console.getTickCount(); }
    @Override public double getAverageTickTime() { return console.getAverageTickTime(); }
    @Override public boolean isTickingWorlds() { return console.isRunning(); }
    @Override public void shutdown() {
        markStopping();
        // The native loop owns cleanup after the current tick has returned.
        console.halt(false);
    }
    @Override public boolean getOnlineMode() { return console.usesAuthentication(); }
    @Override public boolean getAllowEnd() { return console.levelKeys().contains(net.minecraft.world.level.Level.END); }
    @Override public boolean getAllowNether() { return console.isNetherEnabled(); }
    @Override public boolean getAllowFlight() { return console.isFlightAllowed(); }
    @Override public boolean getGenerateStructures() { return console.getProperties().worldOptions.generateStructures(); }
    @Override public org.bukkit.GameMode getDefaultGameMode() { return gameMode(console.getDefaultGameType()); }
    @Override public void setDefaultGameMode(org.bukkit.GameMode mode) {
        java.util.Objects.requireNonNull(mode, "mode");
        requireServerThread();
        console.setDefaultGameType(net.minecraft.world.level.GameType.byId(mode.getValue()));
    }
    @Override public boolean isHardcore() { return console.isHardcore(); }
    @Override public boolean hasWhitelist() { return getHandle().isUsingWhitelist(); }
    @Override public void setWhitelist(boolean value) { console.storeUsingWhiteList(value); }
    @Override public boolean isWhitelistEnforced() { return console.isEnforceWhitelist(); }
    @Override public void setWhitelistEnforced(boolean value) { console.setEnforceWhitelist(value); }
    @Override public int getIdleTimeout() { return console.getPlayerIdleTimeout(); }
    @Override public void setIdleTimeout(int timeout) { console.setPlayerIdleTimeout(timeout); }
    @Override public String getMotd() { return console.getMotd(); }
    @Override public void setMotd(String motd) { console.setMotd(java.util.Objects.requireNonNull(motd)); }
    @Override public String getShutdownMessage() {
        return configuration().bukkit().getString("settings.shutdown-message");
    }
    @Override public net.kyori.adventure.text.Component shutdownMessage() {
        String message = getShutdownMessage();
        return message == null ? null : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(message);
    }
    @Override public boolean shouldSendChatPreviews() { return false; }
    @Override public org.bukkit.Warning.WarningState getWarningState() {
        return org.bukkit.Warning.WarningState.value(configuration().bukkit().getString("settings.deprecated-verbose", "default"));
    }
    private String configuredPermissionMessage() {
        String value = configuration().paper().getString("messages.no-permission");
        if (value == null) value = configuration().bukkit().getString("settings.permission-message");
        if (value == null) value = "I'm sorry, but you do not have permission to perform this command.";
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', value);
    }
    @Override public String getPermissionMessage() { return configuredPermissionMessage(); }
    @Override public net.kyori.adventure.text.Component permissionMessage() {
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(configuredPermissionMessage());
    }
    @Override public boolean suggestPlayerNamesWhenNullTabCompletions() {
        return configuration().paper().getBoolean("commands.suggest-player-names-when-null-tab-completions", false);
    }
    @Override public net.kyori.adventure.text.Component motd() {
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(getMotd());
    }
    @Override public void motd(net.kyori.adventure.text.Component motd) {
        setMotd(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(java.util.Objects.requireNonNull(motd)));
    }
    @Override public SimpleCommandMap getCommandMap() { return commandMap; }
    @Override public PluginManager getPluginManager() { return pluginManager; }
    @Override protected void clearPluginState() {
        helpMap.resetForReload();
        commandMap.synchronizeNativeCommands(console.getCommands(), bukkitCommandTree::isBukkitOrigin);
    }
    @Override protected void reloadServerResources() {
        dev.meldrite.v1201.compat.NativeServerProperties.reload(console);
        dev.meldrite.v1201.compat.NativeWorldSettings.reloadDefaults(console);
        reloadWhitelist();
        reloadData();
    }
    @Override protected void publishReloadedPlugins() {
        refreshHelpMap();
        getConsoleSender().recalculatePermissions();
        for (var player : getOnlinePlayers()) player.recalculatePermissions();
        syncCommands();
    }
    @Override public void syncCommands() {
        requireServerThread();
        var commands = console.getCommands();
        bukkitCommandTree.synchronize(this, commands.getDispatcher(), commandMap.getBukkitCommands());
        commandMap.synchronizeNativeCommands(commands, bukkitCommandTree::isBukkitOrigin);
        var players = console.getPlayerList();
        if (players != null) for (var player : players.getPlayers()) commands.sendCommands(player);
    }
    @Override public org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder holder, int size) {
        return createInventory(holder, size, (String) null);
    }
    @Override public org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder holder, int size, String title) {
        if (size < 9 || size > 54 || size % 9 != 0) throw new IllegalArgumentException("Inventory size must be a multiple of 9 between 9 and 54");
        return new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryCustom(holder, size, title);
    }
    @Override public org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder holder, int size, net.kyori.adventure.text.Component title) {
        return createInventory(holder, size, title == null ? null : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(title));
    }
    @Override public org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder holder, InventoryType type) {
        return createInventory(holder, type, (String) null);
    }
    @Override public org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder holder, InventoryType type, String title) {
        java.util.Objects.requireNonNull(type, "type");
        if (!type.isCreatable()) throw new IllegalArgumentException("InventoryType cannot be used to create an inventory: " + type);
        if (type == InventoryType.ANVIL) {
            return new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryAnvil(holder, title);
        }
        if (type == InventoryType.WORKBENCH) {
            return new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryCrafting(
                    new dev.meldrite.v1201.compat.NativeCraftingInput(3, 3), new net.minecraft.world.inventory.ResultContainer(), holder, title);
        }
        return new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryCustom(holder, type, title);
    }
    @Override public org.bukkit.inventory.Inventory createInventory(org.bukkit.inventory.InventoryHolder holder, InventoryType type, net.kyori.adventure.text.Component title) {
        return createInventory(holder, type, title == null ? null : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(title));
    }

    @Override public org.bukkit.inventory.Merchant createMerchant(String title) {
        return new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftMerchantCustom(title == null ? InventoryType.MERCHANT.getDefaultTitle() : title);
    }
    @Override public org.bukkit.inventory.Merchant createMerchant(net.kyori.adventure.text.Component title) {
        return new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftMerchantCustom(java.util.Objects.requireNonNull(title, "title"));
    }

    @Override public boolean addRecipe(Recipe recipe) { return addRecipe(recipe, false); }
    @Override public boolean addRecipe(Recipe recipe, boolean resendRecipes) {
        dev.meldrite.v1201.compat.NativeRecipes.requireThread();
        if (recipe == null) throw new IllegalArgumentException("recipe");
        if (recipe instanceof org.bukkit.craftbukkit.v1_20_R1.inventory.CraftRecipe craft) craft.addToCraftingManager();
        else if (recipe instanceof org.bukkit.inventory.ShapedRecipe || recipe instanceof org.bukkit.inventory.ShapelessRecipe
                || recipe instanceof org.bukkit.inventory.CookingRecipe<?> || recipe instanceof org.bukkit.inventory.StonecuttingRecipe
                || recipe instanceof org.bukkit.inventory.SmithingTransformRecipe || recipe instanceof org.bukkit.inventory.SmithingTrimRecipe) {
            var converted = dev.meldrite.v1201.compat.NativeRecipes.toMinecraft(recipe);
            dev.meldrite.v1201.compat.NativeRecipes.add(console.getRecipeManager(), converted);
        } else if (recipe instanceof org.bukkit.inventory.ComplexRecipe) throw new UnsupportedOperationException("Cannot add custom complex recipe");
        else return false;
        if (resendRecipes) dev.meldrite.v1201.compat.NativeRecipes.synchronize();
        return true;
    }
    @Override public Recipe getRecipe(NamespacedKey key) {
        if (key == null) throw new IllegalArgumentException("recipeKey");
        return console.getRecipeManager().byKey(org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.toMinecraft(key))
                .map(dev.meldrite.v1201.compat.NativeRecipes::fromMinecraft).orElse(null);
    }
    @Override public java.util.List<Recipe> getRecipesFor(ItemStack result) {
        if (result == null) throw new IllegalArgumentException("ItemStack");
        var matches = new java.util.ArrayList<Recipe>();
        for (var nativeRecipe : console.getRecipeManager().getRecipes()) {
            var projected = dev.meldrite.v1201.compat.NativeRecipes.fromMinecraft(nativeRecipe);
            var candidate = projected.getResult();
            if (candidate.getType() == result.getType() && (result.getDurability() == -1 || candidate.getDurability() == result.getDurability())) matches.add(projected);
        }
        return matches;
    }
    @Override public Recipe getCraftingRecipe(ItemStack[] matrix, org.bukkit.World world) {
        if (matrix == null || matrix.length != 9 || world == null) throw new IllegalArgumentException("A 3x3 matrix and world are required");
        var input = new dev.meldrite.v1201.compat.NativeCraftingInput(3, 3);
        for (int i = 0; i < matrix.length; i++) input.setItem(i, org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(matrix[i]));
        return console.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input,
                ((org.bukkit.craftbukkit.v1_20_R1.CraftWorld) world).getHandle()).map(dev.meldrite.v1201.compat.NativeRecipes::fromMinecraft).orElse(null);
    }
    @Override public ItemStack craftItem(ItemStack[] matrix, org.bukkit.World world, org.bukkit.entity.Player player) {
        if (matrix == null || matrix.length != 9 || world == null || player == null) throw new IllegalArgumentException("A 3x3 matrix, world, and player are required");
        dev.meldrite.v1201.compat.NativeRecipes.requireThread();
        var nativePlayer = ((org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer) player).getHandle();
        var nativeWorld = ((org.bukkit.craftbukkit.v1_20_R1.CraftWorld) world).getHandle();
        var handler = new net.minecraft.world.inventory.CraftingMenu(-1, nativePlayer.getInventory());
        var access = (dev.meldrite.v1201.hook.CraftingScreenHandlerAccess) handler;
        var input = access.meldrite$getInput();
        var resultInventory = access.meldrite$getResult();
        var human = (org.bukkit.craftbukkit.v1_20_R1.entity.CraftHumanEntity) player;
        var previewView = new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryView(human,
                new org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryCrafting(input, resultInventory, human),
                human.getInventory(), InventoryType.WORKBENCH, InventoryType.WORKBENCH.getDefaultTitle(), handler, false);
        ((dev.meldrite.v1201.compat.ScreenHandlerBukkitViewAccess) handler).meldrite$setBukkitView(previewView);
        for (int i = 0; i < matrix.length; i++) input.setItem(i, org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(matrix[i]));
        var nativeRecipe = console.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, nativeWorld);
        var output = net.minecraft.world.item.ItemStack.EMPTY;
        if (nativeRecipe.isPresent() && resultInventory.setRecipeUsed(nativeWorld, nativePlayer, nativeRecipe.get())) {
            var crafted = nativeRecipe.get().assemble(input, console.registryAccess());
            if (crafted.isItemEnabled(nativeWorld.enabledFeatures())) output = crafted;
        }
        output = dev.meldrite.v1201.compat.InventoryEventBridge.prepareCraft(nativePlayer, handler, input, resultInventory, output, nativeWorld);
        var remainders = nativeRecipe.isPresent() ? nativeRecipe.get().getRemainingItems(input) : null;
        for (int i = 0; i < matrix.length; i++) {
            var remaining = remainders == null ? net.minecraft.world.item.ItemStack.EMPTY : remainders.get(i);
            matrix[i] = remaining.isEmpty() ? null : org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asBukkitCopy(remaining);
        }
        return org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asBukkitCopy(output);
    }
    @Override public java.util.Iterator<Recipe> recipeIterator() { return new org.bukkit.craftbukkit.v1_20_R1.inventory.RecipeIterator(console.getRecipeManager()); }
    @Override public void clearRecipes() { dev.meldrite.v1201.compat.NativeRecipes.clear(console.getRecipeManager()); }
    @Override public boolean removeRecipe(NamespacedKey key) { return removeRecipe(key, false); }
    @Override public boolean removeRecipe(NamespacedKey key, boolean resendRecipes) {
        if (key == null) throw new IllegalArgumentException("recipeKey");
        boolean removed = dev.meldrite.v1201.compat.NativeRecipes.remove(console.getRecipeManager(), org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.toMinecraft(key));
        if (removed && resendRecipes) dev.meldrite.v1201.compat.NativeRecipes.synchronize();
        return removed;
    }
    @Override public void resetRecipes() { reloadData(); }
    @Override public void reloadData() {
        dev.meldrite.v1201.compat.NativeRecipes.requireThread();
        reloadResourcesAndWait();
    }
    @Override public void updateResources() {
        dev.meldrite.v1201.compat.NativeRecipes.requireThread();
        reloadResourcesAndWait();
    }
    private void reloadResourcesAndWait() {
        var reload = console.reloadResources(console.getPackRepository().getSelectedIds());
        console.managedBlock(reload::isDone);
        reload.join();
    }
    @Override public void updateRecipes() { dev.meldrite.v1201.compat.NativeRecipes.synchronize(); }
}
