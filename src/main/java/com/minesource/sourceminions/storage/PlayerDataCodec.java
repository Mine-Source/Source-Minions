package com.minesource.sourceminions.storage;

import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.AutomationProfile;
import com.minesource.sourceminions.model.Destination;
import com.minesource.sourceminions.model.FullPolicy;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStats;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.Specialization;
import com.minesource.sourceminions.model.Vault;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * YAML (de)serialisation of one player file. Runs on the main thread only (ItemStacks are touched);
 * the resulting String is what travels to the IO thread.
 * Format changes bump FORMAT_VERSION and add a step in migrate().
 */
public final class PlayerDataCodec {

    public static final int FORMAT_VERSION = 2;

    private final Settings settings;
    private final Logger log;

    public PlayerDataCodec(Settings settings, Logger log) {
        this.settings = settings;
        this.log = log;
    }

    // ----------------------------------------------------------------- write
    public String serialize(PlayerData pd) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("format-version", FORMAT_VERSION);
        y.set("uuid", pd.uuid.toString());
        y.set("name", pd.name);
        y.set("lang", pd.lang);
        y.set("alerts", pd.alerts);
        y.set("sounds", pd.sounds);
        y.set("bonus-slots", pd.bonusSlots);
        y.set("total-produced", pd.totalProduced);
        y.set("created", pd.createdAt);
        y.set("last-seen", pd.lastSeen);
        y.set("discovered", new ArrayList<>(pd.discovered));
        List<String> trusted = new ArrayList<>();
        pd.trusted.forEach(u -> trusted.add(u.toString()));
        y.set("trusted", trusted);
        for (Map.Entry<Material, Long> e : pd.produced.entrySet()) {
            y.set("produced." + e.getKey().name(), e.getValue());
        }
        writeVault(y, "depot", pd.depot);
        for (Minion m : pd.minions.values()) {
            writeMinion(y, "minions." + m.id, m);
        }
        return y.saveToString();
    }

    private void writeVault(ConfigurationSection y, String path, Vault v) {
        y.set(path + ".size", v.size());
        for (int i = 0; i < v.size(); i++) {
            ItemStack s = v.get(i);
            if (!Items.isEmpty(s)) {
                y.set(path + ".items." + i, s);
            }
        }
    }

    private void writeMinion(ConfigurationSection y, String p, Minion m) {
        y.set(p + ".type", m.typeId);
        y.set(p + ".tier", m.tier);
        y.set(p + ".xp", m.xp);
        y.set(p + ".radius", m.radius);
        y.set(p + ".placed", m.placed);
        y.set(p + ".rev", m.itemRev);
        y.set(p + ".world", m.worldId == null ? null : m.worldId.toString());
        y.set(p + ".world-name", m.worldName);
        y.set(p + ".x", m.x);
        y.set(p + ".y", m.y);
        y.set(p + ".z", m.z);
        y.set(p + ".yaw", (double) m.yaw);
        y.set(p + ".fuel", m.fuelId);
        y.set(p + ".fuel-ms", m.fuelRemainingMs);
        List<String> ups = new ArrayList<>();
        for (String u : m.upgrades) {
            ups.add(u == null ? "-" : u);
        }
        y.set(p + ".upgrades", ups);
        y.set(p + ".storage", m.storageId);
        y.set(p + ".spec", m.spec.name());
        y.set(p + ".spec-at", m.specChangedAt);
        y.set(p + ".profile", m.profile.name());
        List<String> sel = new ArrayList<>();
        m.selective.forEach(mat -> sel.add(mat.name()));
        y.set(p + ".selective", sel);
        y.set(p + ".full-policy", m.fullPolicy.name());
        y.set(p + ".paused", m.paused);
        y.set(p + ".created", m.createdAt);
        y.set(p + ".activity", m.lastActivity);
        y.set(p + ".updated", m.lastUpdate);
        y.set(p + ".carry", m.carryCycles);
        y.set(p + ".mask", m.placedMask);
        y.set(p + ".area-ok", m.areaOk);
        y.set(p + ".liquid", m.liquidSpots);

        Destination d = m.dest;
        y.set(p + ".dest.type", d.type.name());
        y.set(p + ".dest.minion", d.targetMinion == null ? null : d.targetMinion.toString());
        y.set(p + ".dest.world", d.containerWorld == null ? null : d.containerWorld.toString());
        y.set(p + ".dest.x", d.cx);
        y.set(p + ".dest.y", d.cy);
        y.set(p + ".dest.z", d.cz);
        y.set(p + ".dest.whitelist", d.whitelist);
        List<String> filter = new ArrayList<>();
        d.filter.forEach(mat -> filter.add(mat.name()));
        y.set(p + ".dest.filter", filter);

        MinionStats s = m.stats;
        y.set(p + ".stats.actions", s.actions);
        y.set(p + ".stats.worked", s.workedMs);
        y.set(p + ".stats.idle", s.idleMs);
        y.set(p + ".stats.fuel", s.fuelConsumedMs);
        y.set(p + ".stats.total", s.totalProduced);
        y.set(p + ".stats.offline", s.offlineProduced);
        for (Map.Entry<Material, Long> e : s.produced.entrySet()) {
            y.set(p + ".stats.produced." + e.getKey().name(), e.getValue());
        }
        y.set(p + ".history", new ArrayList<>(m.history));
        for (Map.Entry<Material, Long> e : m.pendingDrops.entrySet()) {
            if (e.getValue() > 0) {
                y.set(p + ".pending-drops." + e.getKey().name(), e.getValue());
            }
        }
        writeVault(y, p + ".vault", m.vault);
    }

    // ------------------------------------------------------------------ read
    public PlayerData deserialize(String yaml, UUID expected) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        int version = y.getInt("format-version", 1);
        if (version < 1) {
            throw new InvalidConfigurationException("unsupported player data format version: " + version);
        }
        if (version > FORMAT_VERSION) {
            throw new UnsupportedPlayerDataVersionException(expected, version, FORMAT_VERSION);
        }
        migrate(y, version);
        String uid = y.getString("uuid", expected.toString());
        if (!uid.equals(expected.toString())) {
            throw new InvalidConfigurationException("uuid mismatch: file says " + uid);
        }
        PlayerData pd = new PlayerData(expected, y.getString("name", "?"), settings.depotSlots);
        pd.lang = y.getString("lang");
        pd.alerts = y.getBoolean("alerts", true);
        pd.sounds = y.getBoolean("sounds", true);
        pd.bonusSlots = y.getInt("bonus-slots", 0);
        pd.totalProduced = Math.max(0L, y.getLong("total-produced", 0));
        pd.createdAt = y.getLong("created", System.currentTimeMillis());
        pd.lastSeen = y.getLong("last-seen", pd.createdAt);
        pd.discovered.addAll(y.getStringList("discovered"));
        for (String t : y.getStringList("trusted")) {
            try {
                pd.trusted.add(UUID.fromString(t));
            } catch (IllegalArgumentException ignored) {
                // skip malformed entry
            }
        }
        ConfigurationSection prod = y.getConfigurationSection("produced");
        if (prod != null) {
            for (String k : prod.getKeys(false)) {
                Material mat = Material.matchMaterial(k);
                if (mat != null) {
                    pd.produced.put(mat, Math.max(0L, prod.getLong(k)));
                }
            }
        }
        pd.depot = readVault(y.getConfigurationSection("depot"), settings.depotSlots, true);
        ConfigurationSection ms = y.getConfigurationSection("minions");
        if (ms != null) {
            for (String key : ms.getKeys(false)) {
                try {
                    Minion m = readMinion(ms.getConfigurationSection(key), UUID.fromString(key), expected);
                    pd.minions.put(m.id, m);
                } catch (RuntimeException ex) {
                    // one broken minion must never take the other ones down
                    log.warning("Skipped unreadable minion " + key + " of " + expected + ": " + ex);
                }
            }
        }
        return pd;
    }

    private void migrate(YamlConfiguration y, int from) {
        // Format 1 -> 2 adds optional pending-drops data. Missing values safely default to empty.
        // No destructive migration is required; old player files remain readable.
    }

    private static final int MAX_DEPOT_SLOTS = 540;
    // Type storage (10,000) + three upgrades and one specialization (4 x 10,000) + chest (108).
    private static final int MAX_MINION_VAULT_SLOTS = 50_108;

    private Vault readVault(ConfigurationSection s, int minSize, boolean forceMin) {
        int maxSize = forceMin ? MAX_DEPOT_SLOTS : MAX_MINION_VAULT_SLOTS;
        int storedSize = s == null ? 0 : s.getInt("size", 0);
        int size = Math.max(0, Math.min(storedSize, maxSize));
        if (forceMin) {
            size = Math.max(size, Math.min(minSize, maxSize));
        }
        if (storedSize > maxSize) {
            log.warning("Clamped persisted vault size " + storedSize + " to " + maxSize
                    + " slots at " + (forceMin ? "depot" : "minion storage") + ".");
        }
        Vault v = new Vault(size);
        ConfigurationSection items = s == null ? null : s.getConfigurationSection("items");
        if (items != null) {
            for (String k : items.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(k);
                    if (slot < 0 || slot >= maxSize) {
                        log.warning("Skipped persisted vault slot outside the supported range: " + k);
                        continue;
                    }
                    ItemStack st = items.getItemStack(k);
                    if (st != null) {
                        if (slot >= v.size()) {
                            v.resize(slot + 1);
                        }
                        v.set(slot, st);
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore malformed slot keys without rejecting the player's other data.
                }
            }
        }
        return v;
    }

    private Minion readMinion(ConfigurationSection s, UUID id, UUID owner) {
        List<String> ups = s.getStringList("upgrades");
        int upgradeSlots = Math.min(3, Math.max(settings.upgradeSlots, ups.size()));
        if (ups.size() > 3) {
            log.warning("Clamped persisted upgrade sockets from " + ups.size() + " to 3 for minion " + id + ".");
        }
        Minion m = new Minion(id, owner, s.getString("type", "unknown"), upgradeSlots);
        m.tier = Math.max(1, s.getInt("tier", 1));
        m.xp = s.getLong("xp", 0);
        m.radius = com.minesource.sourceminions.util.Area.clampRadius(s.getInt("radius", settings.areaRadius));
        m.placed = s.getBoolean("placed", false);
        m.itemRev = s.getInt("rev", 0);
        String w = s.getString("world");
        if (w != null) {
            try {
                m.worldId = UUID.fromString(w);
            } catch (IllegalArgumentException ignored) {
                m.worldId = null;
            }
        }
        m.worldName = s.getString("world-name");
        m.x = s.getInt("x");
        m.y = s.getInt("y");
        m.z = s.getInt("z");
        m.yaw = (float) s.getDouble("yaw", 0);
        if (m.placed && m.worldId == null) {
            m.placed = false;   // cannot be located: keep it safely as an item
        }
        m.fuelId = s.getString("fuel");
        m.fuelRemainingMs = s.getLong("fuel-ms", 0);
        for (int i = 0; i < ups.size() && i < m.upgrades.length; i++) {
            m.upgrades[i] = "-".equals(ups.get(i)) ? null : ups.get(i);
        }
        m.storageId = s.getString("storage");
        m.spec = Specialization.parse(s.getString("spec"));
        m.specChangedAt = s.getLong("spec-at", 0);
        m.profile = AutomationProfile.parse(s.getString("profile"));
        for (String sm : s.getStringList("selective")) {
            Material mat = Material.matchMaterial(sm);
            if (mat != null) {
                m.selective.add(mat);
            }
        }
        m.fullPolicy = FullPolicy.parse(s.getString("full-policy"), settings.defaultFullPolicy);
        m.paused = s.getBoolean("paused", false);
        m.createdAt = s.getLong("created", System.currentTimeMillis());
        m.lastActivity = s.getLong("activity", m.createdAt);
        m.lastUpdate = s.getLong("updated", System.currentTimeMillis());
        m.carryCycles = s.getDouble("carry", 0);
        m.placedMask = s.getLong("mask", 0);
        m.areaOk = s.getBoolean("area-ok", true);
        m.liquidSpots = s.getInt("liquid", 0);

        Destination d = m.dest;
        try {
            d.type = Destination.Type.valueOf(s.getString("dest.type", "NONE"));
        } catch (IllegalArgumentException ex) {
            d.type = Destination.Type.NONE;
        }
        d.targetMinion = uuidOrNull(s.getString("dest.minion"));
        d.containerWorld = uuidOrNull(s.getString("dest.world"));
        d.cx = s.getInt("dest.x");
        d.cy = s.getInt("dest.y");
        d.cz = s.getInt("dest.z");
        d.whitelist = s.getBoolean("dest.whitelist", false);
        for (String f : s.getStringList("dest.filter")) {
            Material mat = Material.matchMaterial(f);
            if (mat != null) {
                d.filter.add(mat);
            }
        }

        MinionStats st = m.stats;
        st.actions = Math.max(0L, s.getLong("stats.actions"));
        st.workedMs = Math.max(0L, s.getLong("stats.worked"));
        st.idleMs = Math.max(0L, s.getLong("stats.idle"));
        st.fuelConsumedMs = Math.max(0L, s.getLong("stats.fuel"));
        st.totalProduced = Math.max(0L, s.getLong("stats.total"));
        st.offlineProduced = Math.max(0L, s.getLong("stats.offline"));
        ConfigurationSection pr = s.getConfigurationSection("stats.produced");
        if (pr != null) {
            for (String k : pr.getKeys(false)) {
                Material mat = Material.matchMaterial(k);
                if (mat != null) {
                    st.produced.put(mat, Math.max(0L, pr.getLong(k)));
                }
            }
        }
        ConfigurationSection pendingDrops = s.getConfigurationSection("pending-drops");
        if (pendingDrops != null) {
            for (String key : pendingDrops.getKeys(false)) {
                Material material = Material.matchMaterial(key);
                long amount = pendingDrops.getLong(key, 0);
                if (material != null && !material.isAir() && amount > 0) {
                    m.pendingDrops.put(material, amount);
                }
            }
        }
        m.history.addAll(s.getStringList("history"));
        while (m.history.size() > Minion.HISTORY_MAX) {
            m.history.pollFirst();
        }
        m.vault = readVault(s.getConfigurationSection("vault"), 0, false);
        m.status = m.placed ? com.minesource.sourceminions.model.MinionStatus.UNLOADED : com.minesource.sourceminions.model.MinionStatus.IN_ITEM;
        return m;
    }

    private static UUID uuidOrNull(String s) {
        if (s == null) {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
