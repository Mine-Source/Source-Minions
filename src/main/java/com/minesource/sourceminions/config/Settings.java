package com.minesource.sourceminions.config;

import com.minesource.sourceminions.model.AutomationProfile;
import com.minesource.sourceminions.model.Category;
import com.minesource.sourceminions.model.Cost;
import com.minesource.sourceminions.model.Effects;
import com.minesource.sourceminions.model.FullPolicy;
import com.minesource.sourceminions.model.ProfileDef;
import com.minesource.sourceminions.model.SpecDef;
import com.minesource.sourceminions.model.Specialization;
import com.minesource.sourceminions.model.StorageDef;
import com.minesource.sourceminions.util.Area;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Typed view over config.yml, storage.yml and performance.yml. Re-created on every reload. */
public final class Settings {

    // config.yml
    public String language;
    public String prefix;
    public boolean debug;
    public int baseSlots, maxSlots, discoveriesPerSlot, discoverySlotCap;
    public int areaRadius, upgradeSlots, maxPerChunk;
    public boolean allowTransfer, workWhileOwnerOffline, protectWorkBlocks, remoteMenuAccess, standShowName;
    public Set<String> enabledWorlds = new HashSet<>();
    public Set<String> disabledWorlds = new HashSet<>();
    public boolean offlineEnabled;
    public long offlineMaxMs, offlineMinGapMs;
    public double minDelaySeconds, maxSpeedBonus, minSpeedBonus, maxOutputChance;
    public double xpBase, xpGrowth, levelSpeedBonus;
    public int maxLevel;
    public boolean sharingEnabled, trustedCollect, trustedInsert, trustedUpgrade;
    public boolean particles, sounds;
    public final Map<AutomationProfile, ProfileDef> profiles = new EnumMap<>(AutomationProfile.class);
    public final Map<Specialization, SpecDef> specs = new EnumMap<>(Specialization.class);

    // storage.yml
    public int depotSlots;
    public FullPolicy defaultFullPolicy;
    public int maxDropItems;
    public boolean alertFull;
    public long alertCooldownMs;
    public final Map<String, StorageDef> storages = new LinkedHashMap<>();
    public long logisticsIntervalMs;
    public int logisticsMaxItems, containerRadius;
    public boolean allowContainers;

    // performance.yml
    public int intervalTicks, maxCostPerTick, catchupsPerTick, spawnsPerTick, parsePerTick;
    public double maxMillisPerTick;
    public final Map<Category, Integer> costs = new EnumMap<>(Category.class);
    public boolean adaptive;
    public double tpsLow, tpsCritical, minFactor, recoverPerSecond, heavySuspendBelow, cosmeticsSuspendBelow;
    public int autosaveSeconds, serializationsPerTick, menuRefreshTicks;
    public boolean keepBackups;
    public long rescanMs;

    public static Settings load(JavaPlugin plugin) {
        Settings s = new Settings();
        s.readConfig(ConfigFiles.load(plugin, "config.yml"));
        s.readStorage(ConfigFiles.load(plugin, "storage.yml"));
        s.readPerformance(ConfigFiles.load(plugin, "performance.yml"));
        return s;
    }

    private void readConfig(YamlConfiguration c) {
        language = c.getString("language", "es").toLowerCase(Locale.ROOT);
        prefix = c.getString("prefix", "&8[&bSourceMinions&8] &7");
        debug = c.getBoolean("debug", false);
        baseSlots = c.getInt("slots.base", 5);
        maxSlots = c.getInt("slots.max", 60);
        discoveriesPerSlot = Math.max(1, c.getInt("slots.discoveries-per-slot", 4));
        discoverySlotCap = c.getInt("slots.discovery-slot-cap", 25);
        areaRadius = Area.clampRadius(c.getInt("minions.area-radius", 2));
        upgradeSlots = Math.max(0, Math.min(3, c.getInt("minions.upgrade-slots", 2)));
        allowTransfer = c.getBoolean("minions.allow-transfer", false);
        workWhileOwnerOffline = c.getBoolean("minions.work-while-owner-offline", false);
        protectWorkBlocks = c.getBoolean("minions.protect-work-blocks", true);
        remoteMenuAccess = c.getBoolean("minions.remote-menu-access", true);
        maxPerChunk = c.getInt("minions.max-per-chunk", 16);
        standShowName = c.getBoolean("minions.stand-show-name", true);
        enabledWorlds = lowerSet(c.getStringList("minions.enabled-worlds"));
        disabledWorlds = lowerSet(c.getStringList("minions.disabled-worlds"));
        offlineEnabled = c.getBoolean("offline.enabled", true);
        offlineMaxMs = (long) (c.getDouble("offline.max-hours", 24) * 3_600_000L);
        offlineMinGapMs = c.getLong("offline.min-gap-seconds", 20) * 1000L;
        minDelaySeconds = Math.max(0.2, c.getDouble("limits.min-delay-seconds", 1.5));
        maxSpeedBonus = c.getDouble("limits.max-speed-bonus", 3.0);
        minSpeedBonus = c.getDouble("limits.min-speed-bonus", -0.5);
        maxOutputChance = c.getDouble("limits.max-output-chance", 1.0);
        xpBase = Math.max(1, c.getDouble("progression.xp-base", 120));
        xpGrowth = Math.max(1.0, c.getDouble("progression.xp-growth", 1.30));
        maxLevel = Math.max(1, c.getInt("progression.max-level", 30));
        levelSpeedBonus = c.getDouble("progression.speed-bonus-per-level", 0.004);
        sharingEnabled = c.getBoolean("sharing.enabled", true);
        trustedCollect = c.getBoolean("sharing.trusted-can-collect", true);
        trustedInsert = c.getBoolean("sharing.trusted-can-insert", true);
        trustedUpgrade = c.getBoolean("sharing.trusted-can-upgrade", false);
        particles = c.getBoolean("effects.particles", true);
        sounds = c.getBoolean("effects.sounds", true);

        profiles.clear();
        for (AutomationProfile p : AutomationProfile.values()) {
            ConfigurationSection s = c.getConfigurationSection("profiles." + p.name());
            if (s == null) {
                profiles.put(p, new ProfileDef(1, 1, 0, 85, false));
            } else {
                profiles.put(p, new ProfileDef(s.getDouble("speed", 1), s.getDouble("fuel-use", 1),
                        s.getDouble("output-chance", 0), s.getInt("deposit-threshold", 85), s.getBoolean("selective", false)));
            }
        }
        specs.clear();
        for (Specialization sp : Specialization.values()) {
            if (sp == Specialization.NONE) {
                continue;
            }
            ConfigurationSection s = c.getConfigurationSection("specializations." + sp.name());
            if (s == null) {
                continue;
            }
            specs.put(sp, new SpecDef(Effects.parse(s.getConfigurationSection("effects")), s.getInt("min-tier", 5),
                    s.getLong("cooldown-minutes", 60) * 60_000L, Cost.parseAll(s.getStringList("cost"))));
        }
    }

    private void readStorage(YamlConfiguration c) {
        depotSlots = Math.max(9, Math.min(540, c.getInt("depot.slots", 108)));
        defaultFullPolicy = FullPolicy.parse(c.getString("full-policy.default", "STOP"), FullPolicy.STOP);
        maxDropItems = Math.max(1, Math.min(256, c.getInt("full-policy.max-drop-items-per-action", 16)));
        alertFull = c.getBoolean("alerts.storage-full", true);
        alertCooldownMs = c.getLong("alerts.cooldown-seconds", 300) * 1000L;
        storages.clear();
        ConfigurationSection ex = c.getConfigurationSection("extra-storages");
        if (ex != null) {
            for (String id : ex.getKeys(false)) {
                ConfigurationSection s = ex.getConfigurationSection(id);
                if (s == null) {
                    continue;
                }
                storages.put(id, new StorageDef(id, s.getString("name", id),
                        Items.material(s.getString("material"), Material.CHEST), Math.max(1, s.getInt("slots", 3))));
            }
        }
        logisticsIntervalMs = Math.max(1, c.getLong("logistics.interval-seconds", 10)) * 1000L;
        logisticsMaxItems = Math.max(1, c.getInt("logistics.max-items-per-transfer", 256));
        allowContainers = c.getBoolean("logistics.allow-containers", true);
        containerRadius = Math.max(1, c.getInt("logistics.container-link-radius", 48));
    }

    private void readPerformance(YamlConfiguration c) {
        intervalTicks = Math.max(1, c.getInt("scheduler.interval-ticks", 1));
        maxCostPerTick = Math.max(1, c.getInt("scheduler.max-cost-per-tick", 40));
        maxMillisPerTick = Math.max(0.2, c.getDouble("scheduler.max-millis-per-tick", 3.0));
        catchupsPerTick = Math.max(1, c.getInt("scheduler.catchups-per-tick", 8));
        spawnsPerTick = Math.max(1, c.getInt("scheduler.stand-spawns-per-tick", 6));
        parsePerTick = Math.max(1, c.getInt("scheduler.data-parse-per-tick", 6));
        costs.clear();
        for (Category cat : Category.values()) {
            costs.put(cat, Math.max(1, c.getInt("scheduler.costs." + cat.name(), 1)));
        }
        adaptive = c.getBoolean("adaptive.enabled", true);
        tpsLow = c.getDouble("adaptive.tps-low", 18.5);
        tpsCritical = c.getDouble("adaptive.tps-critical", 16.0);
        minFactor = Math.max(0.05, Math.min(1.0, c.getDouble("adaptive.min-factor", 0.2)));
        recoverPerSecond = Math.max(0.01, c.getDouble("adaptive.recover-per-second", 0.10));
        heavySuspendBelow = c.getDouble("adaptive.heavy-suspend-below", 0.5);
        cosmeticsSuspendBelow = c.getDouble("adaptive.cosmetics-suspend-below", 0.75);
        autosaveSeconds = Math.max(10, c.getInt("saving.autosave-seconds", 120));
        serializationsPerTick = Math.max(1, c.getInt("saving.serializations-per-tick", 2));
        keepBackups = c.getBoolean("saving.keep-backups", true);
        rescanMs = Math.max(5, c.getLong("cache.area-rescan-seconds", 60)) * 1000L;
        menuRefreshTicks = Math.max(5, c.getInt("menus.refresh-ticks", 20));
    }

    private static Set<String> lowerSet(java.util.List<String> l) {
        Set<String> out = new HashSet<>();
        for (String s : l) {
            out.add(s.toLowerCase(Locale.ROOT));
        }
        return out;
    }

    public boolean worldAllowed(String worldName) {
        String w = worldName.toLowerCase(Locale.ROOT);
        if (disabledWorlds.contains(w)) {
            return false;
        }
        return enabledWorlds.isEmpty() || enabledWorlds.contains(w);
    }
}
