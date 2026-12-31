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
import java.util.List;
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
    public int areaRadius, upgradeSlots, maxPerChunk, maxPerOwnerChunk, maxPerIsland;
    public final Map<String, Integer> maxPerWorld = new LinkedHashMap<>();
    public boolean allowTransfer, workWhileOwnerOffline, protectWorkBlocks, remoteMenuAccess, standShowName, standSmall;
    public boolean worldGuardEnabled, griefPreventionEnabled, bentoBoxEnabled, superiorSkyblockEnabled;
    public boolean landsEnabled;
    public Set<String> enabledWorlds = new HashSet<>();
    public Set<String> disabledWorlds = new HashSet<>();
    public boolean offlineEnabled;
    public long offlineMaxMs, offlineMinGapMs;
    public double minDelaySeconds, maxSpeedBonus, minSpeedBonus, maxOutputChance;
    public double xpBase, xpGrowth, levelSpeedBonus;
    public int maxLevel;
    public boolean collectionEnabled;
    public List<Long> collectionSlotMilestones = List.of();
    public List<Long> collectionMaterialMilestones = List.of();
    public List<Long> collectionMaterialSlotMilestones = List.of();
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

    /** Validates operator-controlled numeric and enum ranges before a reload is committed. */
    public static void validate(JavaPlugin plugin) {
        YamlConfiguration c = ConfigFiles.load(plugin, "config.yml");
        YamlConfiguration st = ConfigFiles.load(plugin, "storage.yml");
        YamlConfiguration pf = ConfigFiles.load(plugin, "performance.yml");

        range(c.getInt("slots.base", 5), 0, 1000, "config.yml: slots.base");
        range(c.getInt("slots.max", 60), 1, 1000, "config.yml: slots.max");
        if (c.getInt("slots.max", 60) < c.getInt("slots.base", 5)) {
            throw new IllegalArgumentException("config.yml: slots.max must be greater than or equal to slots.base");
        }
        range(c.getInt("slots.discoveries-per-slot", 4), 1, 10000, "config.yml: slots.discoveries-per-slot");
        range(c.getInt("slots.discovery-slot-cap", 25), 0, 1000, "config.yml: slots.discovery-slot-cap");
        range(c.getInt("minions.area-radius", 2), 1, 3, "config.yml: minions.area-radius");
        range(c.getInt("minions.upgrade-slots", 2), 0, 3, "config.yml: minions.upgrade-slots");
        range(c.getInt("minions.max-per-chunk", 16), 1, 1000, "config.yml: minions.max-per-chunk");
        range(c.getInt("minions.max-per-owner-per-chunk", 0), 0, 1000,
                "config.yml: minions.max-per-owner-per-chunk");
        range(c.getInt("minions.max-per-island", 0), 0, 10000,
                "config.yml: minions.max-per-island");
        ConfigurationSection worldLimits = c.getConfigurationSection("minions.max-per-world");
        if (c.contains("minions.max-per-world") && worldLimits == null) {
            throw new IllegalArgumentException("config.yml: minions.max-per-world must be a section of world-name: limit");
        }
        if (worldLimits != null) {
            for (String world : worldLimits.getKeys(false)) {
                integerValue(worldLimits, world, 0, 10000, "config.yml: minions.max-per-world." + world);
            }
        }
        ConfigurationSection protection = c.getConfigurationSection("protection");
        if (c.contains("protection") && protection == null) {
            throw new IllegalArgumentException("config.yml: protection must be a section");
        }
        ConfigurationSection worldGuard = protection == null ? null : protection.getConfigurationSection("worldguard");
        if (protection != null && protection.contains("worldguard") && worldGuard == null) {
            throw new IllegalArgumentException("config.yml: protection.worldguard must be a section");
        }
        if (worldGuard != null && worldGuard.contains("enabled")
                && !(worldGuard.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("config.yml: protection.worldguard.enabled must be true or false");
        }
        ConfigurationSection griefPrevention = protection == null ? null : protection.getConfigurationSection("griefprevention");
        if (protection != null && protection.contains("griefprevention") && griefPrevention == null) {
            throw new IllegalArgumentException("config.yml: protection.griefprevention must be a section");
        }
        if (griefPrevention != null && griefPrevention.contains("enabled")
                && !(griefPrevention.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("config.yml: protection.griefprevention.enabled must be true or false");
        }
        ConfigurationSection bentoBox = protection == null ? null : protection.getConfigurationSection("bentobox");
        if (protection != null && protection.contains("bentobox") && bentoBox == null) {
            throw new IllegalArgumentException("config.yml: protection.bentobox must be a section");
        }
        if (bentoBox != null && bentoBox.contains("enabled")
                && !(bentoBox.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("config.yml: protection.bentobox.enabled must be true or false");
        }
        ConfigurationSection lands = protection == null ? null : protection.getConfigurationSection("lands");
        if (protection != null && protection.contains("lands") && lands == null) {
            throw new IllegalArgumentException("config.yml: protection.lands must be a section");
        }
        if (lands != null && lands.contains("enabled") && !(lands.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("config.yml: protection.lands.enabled must be true or false");
        }
        ConfigurationSection superior = protection == null ? null : protection.getConfigurationSection("superiorskyblock");
        if (protection != null && protection.contains("superiorskyblock") && superior == null) {
            throw new IllegalArgumentException("config.yml: protection.superiorskyblock must be a section");
        }
        if (superior != null && superior.contains("enabled")
                && !(superior.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("config.yml: protection.superiorskyblock.enabled must be true or false");
        }
        decimal(c.getDouble("offline.max-hours", 24), 0, 720, "config.yml: offline.max-hours");
        decimal(c.getDouble("offline.min-gap-seconds", 20), 0, 86400, "config.yml: offline.min-gap-seconds");
        decimal(c.getDouble("limits.min-delay-seconds", 1.5), 0.2, 3600, "config.yml: limits.min-delay-seconds");
        decimal(c.getDouble("limits.max-speed-bonus", 3), 0, 100, "config.yml: limits.max-speed-bonus");
        decimal(c.getDouble("limits.min-speed-bonus", -0.5), -0.99, 0, "config.yml: limits.min-speed-bonus");
        decimal(c.getDouble("limits.max-output-chance", 1), 0, 1, "config.yml: limits.max-output-chance");
        decimal(c.getDouble("progression.xp-base", 120), 1, 1.0E12, "config.yml: progression.xp-base");
        decimal(c.getDouble("progression.xp-growth", 1.3), 1, 100, "config.yml: progression.xp-growth");
        range(c.getInt("progression.max-level", 30), 1, 10000, "config.yml: progression.max-level");
        decimal(c.getDouble("progression.speed-bonus-per-level", 0.004), 0, 1, "config.yml: progression.speed-bonus-per-level");
        Object rawMilestones = c.get("collection.slot-milestones");
        if (rawMilestones != null && !(rawMilestones instanceof List<?>)) {
            throw new IllegalArgumentException("config.yml: collection.slot-milestones must be a list of positive whole numbers");
        }
        long previousMilestone = 0;
        if (rawMilestones instanceof List<?> milestones) {
            for (Object value : milestones) {
                if (!(value instanceof Number number)) {
                    throw new IllegalArgumentException("config.yml: collection.slot-milestones must contain only whole numbers");
                }
                double numeric = number.doubleValue();
                long milestone = number.longValue();
                if (!Double.isFinite(numeric) || numeric != milestone || milestone <= previousMilestone) {
                    throw new IllegalArgumentException("config.yml: collection.slot-milestones must contain strictly increasing positive whole numbers");
                }
                previousMilestone = milestone;
            }
        }

        Object rawMaterialMilestones = c.get("collection.material-milestones");
        if (rawMaterialMilestones != null && !(rawMaterialMilestones instanceof List<?>)) {
            throw new IllegalArgumentException("config.yml: collection.material-milestones must be a list of positive whole numbers");
        }
        previousMilestone = 0;
        if (rawMaterialMilestones instanceof List<?> milestones) {
            for (Object value : milestones) {
                if (!(value instanceof Number number)) {
                    throw new IllegalArgumentException("config.yml: collection.material-milestones must contain only whole numbers");
                }
                double numeric = number.doubleValue();
                long milestone = number.longValue();
                if (!Double.isFinite(numeric) || numeric != milestone || milestone <= previousMilestone) {
                    throw new IllegalArgumentException("config.yml: collection.material-milestones must contain strictly increasing positive whole numbers");
                }
                previousMilestone = milestone;
            }
        }

        Object rawMaterialSlotMilestones = c.get("collection.material-slot-milestones");
        if (rawMaterialSlotMilestones != null && !(rawMaterialSlotMilestones instanceof List<?>)) {
            throw new IllegalArgumentException("config.yml: collection.material-slot-milestones must be a list of positive whole numbers");
        }
        previousMilestone = 0;
        if (rawMaterialSlotMilestones instanceof List<?> milestones) {
            for (Object value : milestones) {
                if (!(value instanceof Number number)) {
                    throw new IllegalArgumentException("config.yml: collection.material-slot-milestones must contain only whole numbers");
                }
                double numeric = number.doubleValue();
                long milestone = number.longValue();
                if (!Double.isFinite(numeric) || numeric != milestone || milestone <= previousMilestone) {
                    throw new IllegalArgumentException("config.yml: collection.material-slot-milestones must contain strictly increasing positive whole numbers");
                }
                previousMilestone = milestone;
            }
        }

        ConfigurationSection profiles = c.getConfigurationSection("profiles");
        if (c.contains("profiles") && profiles == null) {
            throw new IllegalArgumentException("config.yml: profiles must be a section");
        }
        if (profiles != null) {
            for (String id : profiles.getKeys(false)) {
                try {
                    AutomationProfile.valueOf(id.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("config.yml: profiles contains unknown profile '" + id + "'");
                }
                ConfigurationSection profile = profiles.getConfigurationSection(id);
                if (profile == null) throw new IllegalArgumentException("config.yml: profiles." + id + " must be a section");
                decimalValue(profile, "speed", 0.01, 100, "config.yml: profiles." + id + ".speed");
                decimalValue(profile, "fuel-use", 0, 100, "config.yml: profiles." + id + ".fuel-use");
                decimalValue(profile, "output-chance", 0, 1, "config.yml: profiles." + id + ".output-chance");
                integerValue(profile, "deposit-threshold", 0, 100, "config.yml: profiles." + id + ".deposit-threshold");
                if (profile.contains("selective") && !(profile.get("selective") instanceof Boolean)) {
                    throw new IllegalArgumentException("config.yml: profiles." + id + ".selective must be true or false");
                }
            }
        }

        ConfigurationSection specializations = c.getConfigurationSection("specializations");
        if (c.contains("specializations") && specializations == null) {
            throw new IllegalArgumentException("config.yml: specializations must be a section");
        }
        if (specializations != null) {
            for (String id : specializations.getKeys(false)) {
                try {
                    Specialization parsed = Specialization.valueOf(id.toUpperCase(Locale.ROOT));
                    if (parsed == Specialization.NONE) throw new IllegalArgumentException();
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("config.yml: specializations contains unknown specialization '" + id + "'");
                }
                ConfigurationSection specialization = specializations.getConfigurationSection(id);
                if (specialization == null) throw new IllegalArgumentException("config.yml: specializations." + id + " must be a section");
                integerValue(specialization, "min-tier", 1, 10000, "config.yml: specializations." + id + ".min-tier");
                integerValue(specialization, "cooldown-minutes", 0, 525600, "config.yml: specializations." + id + ".cooldown-minutes");
                Object rawCost = specialization.get("cost");
                if (rawCost != null && !(rawCost instanceof List<?>)) {
                    throw new IllegalArgumentException("config.yml: specializations." + id + ".cost must be a list of MATERIAL:amount entries");
                }
                if (rawCost instanceof List<?> costs) {
                    for (Object rawEntry : costs) {
                        if (!(rawEntry instanceof String entry) || entry.isBlank()) {
                            throw new IllegalArgumentException("config.yml: specializations." + id + ".cost contains an empty or non-text entry");
                        }
                        String[] parts = entry.trim().split(":", -1);
                        Material material = parts.length >= 1 ? Material.matchMaterial(parts[0].trim()) : null;
                        if (parts.length > 2 || material == null || material.isAir()) {
                            throw new IllegalArgumentException("config.yml: specializations." + id + ".cost has invalid material entry '" + entry + "'");
                        }
                        if (parts.length == 2) {
                            try {
                                if (Integer.parseInt(parts[1].trim()) < 1) throw new NumberFormatException();
                            } catch (NumberFormatException ex) {
                                throw new IllegalArgumentException("config.yml: specializations." + id + ".cost amount must be a positive whole number in '" + entry + "'");
                            }
                        }
                    }
                }
                if (specialization.contains("effects") && specialization.getConfigurationSection("effects") == null) {
                    throw new IllegalArgumentException("config.yml: specializations." + id + ".effects must be a section");
                }
                validateEffects(specialization.getConfigurationSection("effects"), "config.yml: specializations." + id + ".effects");
            }
        }

        validateSection(st, "depot", "storage.yml: depot");
        validateSection(st, "full-policy", "storage.yml: full-policy");
        validateSection(st, "alerts", "storage.yml: alerts");
        validateSection(st, "extra-storages", "storage.yml: extra-storages");
        validateSection(st, "logistics", "storage.yml: logistics");
        integerValue(st, "depot.slots", 9, 540, "storage.yml: depot.slots");
        String policy = st.getString("full-policy.default", "STOP");
        try {
            FullPolicy.valueOf(policy.toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("storage.yml: full-policy.default must be STOP, DISCARD or DROP");
        }
        integerValue(st.getConfigurationSection("full-policy"), "max-drop-items-per-action", 1, 256, "storage.yml: full-policy.max-drop-items-per-action");
        integerValue(st.getConfigurationSection("alerts"), "cooldown-seconds", 0, 86400, "storage.yml: alerts.cooldown-seconds");
        integerValue(st.getConfigurationSection("logistics"), "interval-seconds", 1, 86400, "storage.yml: logistics.interval-seconds");
        integerValue(st.getConfigurationSection("logistics"), "max-items-per-transfer", 1, 100000, "storage.yml: logistics.max-items-per-transfer");
        integerValue(st.getConfigurationSection("logistics"), "container-link-radius", 1, 512, "storage.yml: logistics.container-link-radius");
        if (st.contains("alerts.storage-full") && !(st.get("alerts.storage-full") instanceof Boolean)) {
            throw new IllegalArgumentException("storage.yml: alerts.storage-full must be true or false");
        }
        if (st.contains("logistics.allow-containers") && !(st.get("logistics.allow-containers") instanceof Boolean)) {
            throw new IllegalArgumentException("storage.yml: logistics.allow-containers must be true or false");
        }
        ConfigurationSection extraStorages = st.getConfigurationSection("extra-storages");
        if (extraStorages != null) {
            for (String id : extraStorages.getKeys(false)) {
                if (!id.matches("[a-zA-Z0-9_-]{1,64}")) {
                    throw new IllegalArgumentException("storage.yml: extra-storages contains invalid id '" + id + "'");
                }
                ConfigurationSection storage = extraStorages.getConfigurationSection(id);
                if (storage == null) throw new IllegalArgumentException("storage.yml: extra-storages." + id + " must be a section");
                String materialName = storage.getString("material");
                Material material = materialName == null ? null : Material.matchMaterial(materialName);
                if (material == null || material.isAir()) {
                    throw new IllegalArgumentException("storage.yml: extra-storages." + id + ".material is invalid");
                }
                integerValue(storage, "slots", 1, 108, "storage.yml: extra-storages." + id + ".slots");
                if (storage.contains("name") && !(storage.get("name") instanceof String)) {
                    throw new IllegalArgumentException("storage.yml: extra-storages." + id + ".name must be text");
                }
            }
        }

        range(pf.getInt("scheduler.interval-ticks", 1), 1, 1200, "performance.yml: scheduler.interval-ticks");
        range(pf.getInt("scheduler.max-cost-per-tick", 40), 1, 100000, "performance.yml: scheduler.max-cost-per-tick");
        decimal(pf.getDouble("scheduler.max-millis-per-tick", 3), 0.2, 50, "performance.yml: scheduler.max-millis-per-tick");
        range(pf.getInt("scheduler.catchups-per-tick", 8), 1, 256, "performance.yml: scheduler.catchups-per-tick");
        range(pf.getInt("scheduler.stand-spawns-per-tick", 6), 1, 256, "performance.yml: scheduler.stand-spawns-per-tick");
        range(pf.getInt("scheduler.data-parse-per-tick", 6), 1, 256, "performance.yml: scheduler.data-parse-per-tick");
        decimal(pf.getDouble("adaptive.tps-low", 18.5), 0, 20, "performance.yml: adaptive.tps-low");
        decimal(pf.getDouble("adaptive.tps-critical", 16), 0, 20, "performance.yml: adaptive.tps-critical");
        if (pf.getDouble("adaptive.tps-critical", 16) > pf.getDouble("adaptive.tps-low", 18.5)) {
            throw new IllegalArgumentException("performance.yml: adaptive.tps-critical must not exceed adaptive.tps-low");
        }
        decimal(pf.getDouble("adaptive.min-factor", 0.2), 0.05, 1, "performance.yml: adaptive.min-factor");
        decimal(pf.getDouble("adaptive.heavy-suspend-below", 0.5), 0, 1, "performance.yml: adaptive.heavy-suspend-below");
        decimal(pf.getDouble("adaptive.cosmetics-suspend-below", 0.75), 0, 1, "performance.yml: adaptive.cosmetics-suspend-below");
        decimal(pf.getDouble("adaptive.recover-per-second", 0.1), 0.001, 10, "performance.yml: adaptive.recover-per-second");
        range(pf.getInt("saving.autosave-seconds", 120), 10, 86400, "performance.yml: saving.autosave-seconds");
        range(pf.getInt("saving.serializations-per-tick", 2), 1, 256, "performance.yml: saving.serializations-per-tick");
        range(pf.getInt("cache.area-rescan-seconds", 60), 5, 86400, "performance.yml: cache.area-rescan-seconds");
        range(pf.getInt("menus.refresh-ticks", 20), 5, 1200, "performance.yml: menus.refresh-ticks");
    }



    private static void validateSection(ConfigurationSection root, String key, String path) {
        if (root.contains(key) && root.getConfigurationSection(key) == null) {
            throw new IllegalArgumentException(path + " must be a section");
        }
    }

    private static void validateEffects(ConfigurationSection effects, String path) {
        if (effects == null) return;
        Set<String> allowed = Set.of("speed", "output-chance", "storage-slots", "fuel-saving", "xp",
                "waste-reduction", "auto-smelt", "compact", "auto-deposit", "rare-mult");
        for (String key : effects.getKeys(false)) {
            if (!allowed.contains(key)) throw new IllegalArgumentException(path + " contains unknown key '" + key + "'");
        }
        validateEffectNumber(effects, "speed", -0.99, 100, path);
        validateEffectNumber(effects, "output-chance", -1, 100, path);
        validateEffectNumber(effects, "fuel-saving", -10, 0.99, path);
        validateEffectNumber(effects, "xp", -1, 1000, path);
        validateEffectNumber(effects, "waste-reduction", -1, 1, path);
        validateEffectNumber(effects, "rare-mult", 0.1, 10, path);
        if (effects.contains("storage-slots")) {
            Object raw = effects.get("storage-slots");
            if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                    || number.doubleValue() != number.intValue() || number.intValue() < 0 || number.intValue() > 10000) {
                throw new IllegalArgumentException(path + ".storage-slots must be a whole number between 0 and 10000");
            }
        }
        for (String key : List.of("auto-smelt", "compact", "auto-deposit")) {
            if (effects.contains(key) && !(effects.get(key) instanceof Boolean)) {
                throw new IllegalArgumentException(path + "." + key + " must be true or false");
            }
        }
    }

    private static void validateEffectNumber(ConfigurationSection section, String key, double min, double max, String path) {
        if (!section.contains(key)) return;
        Object raw = section.get(key);
        if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                || number.doubleValue() < min || number.doubleValue() > max) {
            throw new IllegalArgumentException(path + "." + key + " must be a finite number between " + min + " and " + max);
        }
    }


    private static void decimalValue(ConfigurationSection section, String key,
                                      double min, double max, String path) {
        if (!section.contains(key)) return;
        Object raw = section.get(key);
        if (!(raw instanceof Number number)) {
            throw new IllegalArgumentException(path + " must be a number");
        }
        decimal(number.doubleValue(), min, max, path);
    }

    private static void integerValue(ConfigurationSection section, String key,
                                     int min, int max, String path) {
        if (!section.contains(key)) return;
        Object raw = section.get(key);
        if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                || number.doubleValue() != number.intValue()) {
            throw new IllegalArgumentException(path + " must be a whole number");
        }
        range(number.intValue(), min, max, path);
    }

    private static void range(int value, int min, int max, String path) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(path + " must be between " + min + " and " + max);
        }
    }

    private static void decimal(double value, double min, double max, String path) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(path + " must be between " + min + " and " + max);
        }
    }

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
        maxPerOwnerChunk = c.getInt("minions.max-per-owner-per-chunk", 0);
        maxPerIsland = c.getInt("minions.max-per-island", 0);
        maxPerWorld.clear();
        ConfigurationSection worldLimits = c.getConfigurationSection("minions.max-per-world");
        if (worldLimits != null) {
            for (String world : worldLimits.getKeys(false)) {
                maxPerWorld.put(world.toLowerCase(Locale.ROOT), worldLimits.getInt(world));
            }
        }
        standShowName = c.getBoolean("minions.stand-show-name", true);
        standSmall = c.getBoolean("minions.stand-small", true);
        worldGuardEnabled = c.getBoolean("protection.worldguard.enabled", true);
        griefPreventionEnabled = c.getBoolean("protection.griefprevention.enabled", true);
        bentoBoxEnabled = c.getBoolean("protection.bentobox.enabled", true);
        superiorSkyblockEnabled = c.getBoolean("protection.superiorskyblock.enabled", true);
        landsEnabled = c.getBoolean("protection.lands.enabled", true);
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
        collectionEnabled = c.getBoolean("collection.enabled", true);
        collectionSlotMilestones = List.copyOf(c.getLongList("collection.slot-milestones"));
        collectionMaterialMilestones = List.copyOf(c.getLongList("collection.material-milestones"));
        collectionMaterialSlotMilestones = List.copyOf(c.getLongList("collection.material-slot-milestones"));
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
