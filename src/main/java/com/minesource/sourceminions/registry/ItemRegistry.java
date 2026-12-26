package com.minesource.sourceminions.registry;

import com.minesource.sourceminions.model.Category;
import com.minesource.sourceminions.model.Effects;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.model.UpgradePreset;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Collection;
import java.util.HashSet;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** Fuels, upgrades and the processing tables (smelting / compacting). */
public final class ItemRegistry {

    public record Compact(Material to, int amount) {
    }

    private volatile Map<String, FuelDef> fuels = Map.of();
    private volatile Map<String, UpgradeDef> upgrades = Map.of();
    private volatile Map<String, UpgradePreset> presets = Map.of();
    private volatile Map<Material, Material> smelting = Map.of();
    private volatile Map<Material, Compact> compacting = Map.of();

    /** Validates editable item catalogs before a reload can replace the active registry. */
    public void loadStrict(YamlConfiguration fuelsYml, YamlConfiguration upgradesYml, Logger log, Set<String> knownTypeIds) {
        ConfigurationSection fs = fuelsYml.getConfigurationSection("fuels");
        if (fs != null) {
            for (String id : fs.getKeys(false)) {
                ConfigurationSection fuel = fs.getConfigurationSection(id);
                if (fuel == null) throw new IllegalArgumentException("fuels.yml: fuels." + id + " must be a section");
                validateId(id, "fuels.yml: fuels");
                Material material = Items.material(fuel.getString("material"), null);
                if (material == null || material.isAir()) {
                    throw new IllegalArgumentException("fuels.yml: fuels." + id + ".material is invalid");
                }
                if (fuel.contains("permanent") && !(fuel.get("permanent") instanceof Boolean)) {
                    throw new IllegalArgumentException("fuels.yml: fuels." + id + ".permanent must be true or false");
                }
                if (fuel.contains("effects") && fuel.getConfigurationSection("effects") == null) {
                    throw new IllegalArgumentException("fuels.yml: fuels." + id + ".effects must be a section");
                }
                if (!fuel.getBoolean("permanent", false)) {
                    if (fuel.contains("duration-minutes") && !(fuel.get("duration-minutes") instanceof Number)) {
                        throw new IllegalArgumentException("fuels.yml: fuels." + id + ".duration-minutes must be a number");
                    }
                    double duration = fuel.getDouble("duration-minutes", 30);
                    if (!Double.isFinite(duration) || duration < 0.1 || duration > 525600) {
                        throw new IllegalArgumentException("fuels.yml: fuels." + id + ".duration-minutes must be between 0.1 and 525600");
                    }
                }
                validateEffects(fuel.getConfigurationSection("effects"), "fuels.yml: fuels." + id + ".effects");
            }
        }
        ConfigurationSection us = upgradesYml.getConfigurationSection("upgrades");
        if (us != null) {
            for (String id : us.getKeys(false)) {
                ConfigurationSection upgrade = us.getConfigurationSection(id);
                if (upgrade == null) throw new IllegalArgumentException("upgrades.yml: upgrades." + id + " must be a section");
                validateId(id, "upgrades.yml: upgrades");
                Material material = Items.material(upgrade.getString("material"), null);
                if (material == null || material.isAir()) {
                    throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".material is invalid");
                }
                Object rawCategories = upgrade.get("categories");
                if (rawCategories != null && !(rawCategories instanceof List<?>)) {
                    throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".categories must be a list");
                }
                Set<String> seenCategories = new HashSet<>();
                if (rawCategories instanceof List<?> categoryList) {
                    for (Object rawCategory : categoryList) {
                        if (!(rawCategory instanceof String category) ||
                                (!category.equalsIgnoreCase("ALL") && Category.parse(category, null) == null)) {
                            throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".categories contains invalid value '" + rawCategory + "'");
                        }
                        if (!seenCategories.add(category.toUpperCase(Locale.ROOT))) {
                            throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".categories contains duplicate '" + category + "'");
                        }
                    }
                    if (seenCategories.contains("ALL") && seenCategories.size() > 1) {
                        throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".categories cannot combine ALL with specific categories");
                    }
                }
                Object rawTypes = upgrade.get("types");
                if (rawTypes != null && !(rawTypes instanceof List<?>)) {
                    throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".types must be a list of minion type IDs");
                }
                if (rawTypes instanceof List<?> typeList) {
                    Set<String> seenTypes = new LinkedHashSet<>();
                    for (Object rawType : typeList) {
                        if (!(rawType instanceof String type) || !type.matches("[a-zA-Z0-9_-]+")) {
                            throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".types contains an invalid type id");
                        }
                        String normalized = type.toLowerCase(Locale.ROOT);
                        if (!seenTypes.add(normalized)) {
                            throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".types contains duplicate type '" + type + "'");
                        }
                        if (knownTypeIds == null || !knownTypeIds.contains(normalized)) {
                            throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".types references unknown minion type '" + type + "'");
                        }
                    }
                }
                validateInteger(upgrade, "min-tier", 1, 1, 10000, "upgrades.yml: upgrades." + id + ".min-tier");
                if (upgrade.contains("group") && !(upgrade.get("group") instanceof String)) {
                    throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".group must be text");
                }
                String group = upgrade.getString("group");
                if (group != null && (group.isBlank() || group.length() > 64)) {
                    throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".group must be 1-64 nonblank characters");
                }
                if (upgrade.contains("effects") && upgrade.getConfigurationSection("effects") == null) {
                    throw new IllegalArgumentException("upgrades.yml: upgrades." + id + ".effects must be a section");
                }
                validateEffects(upgrade.getConfigurationSection("effects"), "upgrades.yml: upgrades." + id + ".effects");
            }
        }
        ConfigurationSection presetSection = upgradesYml.getConfigurationSection("presets");
        if (upgradesYml.contains("presets") && presetSection == null) {
            throw new IllegalArgumentException("upgrades.yml: presets must be a section");
        }
        if (presetSection != null) {
            for (String id : presetSection.getKeys(false)) {
                validateId(id, "upgrades.yml: presets");
                ConfigurationSection preset = presetSection.getConfigurationSection(id);
                if (preset == null) throw new IllegalArgumentException("upgrades.yml: presets." + id + " must be a section");
                if (preset.contains("name") && !(preset.get("name") instanceof String)) {
                    throw new IllegalArgumentException("upgrades.yml: presets." + id + ".name must be text");
                }
                Object rawUpgrades = preset.get("upgrades");
                if (!(rawUpgrades instanceof List<?> list) || list.isEmpty() || list.size() > 3) {
                    throw new IllegalArgumentException("upgrades.yml: presets." + id + ".upgrades must contain 1-3 upgrade IDs");
                }
                Set<String> seen = new LinkedHashSet<>();
                Set<String> groups = new HashSet<>();
                for (Object raw : list) {
                    if (!(raw instanceof String upgradeId)) {
                        throw new IllegalArgumentException("upgrades.yml: presets." + id + ".upgrades must contain only IDs");
                    }
                    String normalized = upgradeId.toLowerCase(Locale.ROOT);
                    UpgradeDef def = upgrades.get(normalized);
                    if (def == null) {
                        // The live registry may be empty during initial validation; check the YAML catalog directly.
                        ConfigurationSection configured = upgradesYml.getConfigurationSection("upgrades." + normalized);
                        if (configured == null) {
                            throw new IllegalArgumentException("upgrades.yml: presets." + id + " references unknown upgrade '" + upgradeId + "'");
                        }
                        String group = configured.getString("group");
                        if (group != null && !groups.add(group.toUpperCase(Locale.ROOT))) {
                            throw new IllegalArgumentException("upgrades.yml: presets." + id + " contains conflicting upgrade group '" + group + "'");
                        }
                    } else if (def.group() != null && !groups.add(def.group())) {
                        throw new IllegalArgumentException("upgrades.yml: presets." + id + " contains conflicting upgrade group '" + def.group() + "'");
                    }
                    if (!seen.add(normalized)) {
                        throw new IllegalArgumentException("upgrades.yml: presets." + id + " contains duplicate upgrade '" + upgradeId + "'");
                    }
                }
            }
        }
        ConfigurationSection smelting = upgradesYml.getConfigurationSection("processing.smelting");
        if (smelting != null) {
            for (String key : smelting.getKeys(false)) {
                Material input = Items.material(key, null);
                Material output = Items.material(smelting.getString(key), null);
                if (input == null || input.isAir() || output == null || output.isAir()) {
                    throw new IllegalArgumentException("upgrades.yml: invalid processing.smelting rule '" + key + "'");
                }
            }
        }
        ConfigurationSection compacting = upgradesYml.getConfigurationSection("processing.compacting");
        if (compacting != null) {
            for (String key : compacting.getKeys(false)) {
                ConfigurationSection rule = compacting.getConfigurationSection(key);
                Material input = Items.material(key, null);
                Material output = rule == null ? null : Items.material(rule.getString("to"), null);
                if (rule != null) validateInteger(rule, "amount", 9, 2, 100000, "upgrades.yml: processing.compacting." + key + ".amount");
                int amount = rule == null ? 0 : rule.getInt("amount", 9);
                if (input == null || input.isAir() || output == null || output.isAir() || input == output || amount < 2) {
                    throw new IllegalArgumentException("upgrades.yml: invalid processing.compacting rule '" + key + "'");
                }
            }
        }
        load(fuelsYml, upgradesYml, log);
    }



    private static void validateInteger(ConfigurationSection section, String key, int fallback,
                                         int min, int max, String path) {
        if (!section.contains(key)) return;
        Object raw = section.get(key);
        if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                || number.doubleValue() != number.intValue() || number.intValue() < min || number.intValue() > max) {
            throw new IllegalArgumentException(path + " must be a whole number between " + min + " and " + max);
        }
    }

    private static void validateId(String id, String path) {
        if (id == null || !id.matches("[a-zA-Z0-9_-]{1,64}")) {
            throw new IllegalArgumentException(path + " contains invalid id '" + id + "' (use 1-64 letters, digits, '_' or '-')");
        }
    }

    /** Rejects misspelled, mistyped, non-finite or unbounded bonus values before registry replacement. */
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

    public void load(YamlConfiguration fuelsYml, YamlConfiguration upgradesYml, Logger log) {
        Map<String, FuelDef> f = new LinkedHashMap<>();
        ConfigurationSection fs = fuelsYml.getConfigurationSection("fuels");
        if (fs != null) {
            for (String id : fs.getKeys(false)) {
                ConfigurationSection s = fs.getConfigurationSection(id);
                if (s == null) {
                    continue;
                }
                boolean permanent = s.getBoolean("permanent", false);
                long dur = permanent ? -1 : (long) (s.getDouble("duration-minutes", 30) * 60_000L);
                f.put(id.toLowerCase(Locale.ROOT), new FuelDef(id.toLowerCase(Locale.ROOT), s.getString("name", id),
                        Items.material(s.getString("material"), Material.COAL), dur, permanent,
                        Effects.parse(s.getConfigurationSection("effects"))));
            }
        }
        Map<String, UpgradeDef> u = new LinkedHashMap<>();
        ConfigurationSection us = upgradesYml.getConfigurationSection("upgrades");
        if (us != null) {
            for (String id : us.getKeys(false)) {
                ConfigurationSection s = us.getConfigurationSection(id);
                if (s == null) {
                    continue;
                }
                Set<Category> cats = EnumSet.noneOf(Category.class);
                boolean all = false;
                for (String c : s.getStringList("categories")) {
                    if (c.equalsIgnoreCase("ALL")) {
                        all = true;
                    } else {
                        Category cat = Category.parse(c, null);
                        if (cat != null) {
                            cats.add(cat);
                        }
                    }
                }
                if (all) {
                    cats.clear();
                }
                Set<String> types = new LinkedHashSet<>();
                for (String type : s.getStringList("types")) types.add(type.toLowerCase(Locale.ROOT));
                String group = s.getString("group");
                u.put(id.toLowerCase(Locale.ROOT), new UpgradeDef(id.toLowerCase(Locale.ROOT), s.getString("name", id),
                        Items.material(s.getString("material"), Material.PAPER), cats, Set.copyOf(types),
                        Math.max(1, s.getInt("min-tier", 1)),
                        group == null ? null : group.toUpperCase(Locale.ROOT), Effects.parse(s.getConfigurationSection("effects"))));
            }
        }
        Map<String, UpgradePreset> p = new LinkedHashMap<>();
        ConfigurationSection ps = upgradesYml.getConfigurationSection("presets");
        if (ps != null) {
            for (String id : ps.getKeys(false)) {
                ConfigurationSection section = ps.getConfigurationSection(id);
                if (section == null) continue;
                List<String> presetUpgrades = section.getStringList("upgrades").stream()
                        .map(value -> value.toLowerCase(Locale.ROOT)).toList();
                p.put(id.toLowerCase(Locale.ROOT),
                        new UpgradePreset(id.toLowerCase(Locale.ROOT), section.getString("name", id), presetUpgrades));
            }
        }
        Map<Material, Material> sm = new EnumMap<>(Material.class);
        ConfigurationSection ss = upgradesYml.getConfigurationSection("processing.smelting");
        if (ss != null) {
            for (String k : ss.getKeys(false)) {
                Material in = Items.material(k, null);
                Material out = Items.material(ss.getString(k), null);
                if (in != null && out != null) {
                    sm.put(in, out);
                }
            }
        }
        Map<Material, Compact> cm = new EnumMap<>(Material.class);
        ConfigurationSection cs = upgradesYml.getConfigurationSection("processing.compacting");
        if (cs != null) {
            for (String k : cs.getKeys(false)) {
                Material in = Items.material(k, null);
                ConfigurationSection c = cs.getConfigurationSection(k);
                if (in == null || c == null) {
                    continue;
                }
                Material to = Items.material(c.getString("to"), null);
                int amount = c.getInt("amount", 9);
                if (to != null && amount > 1 && to != in) {
                    cm.put(in, new Compact(to, amount));
                }
            }
        }
        fuels = f;
        upgrades = u;
        presets = p;
        smelting = sm;
        compacting = cm;
        log.info("Loaded " + f.size() + " fuels, " + u.size() + " upgrades, " + p.size() + " presets, " + sm.size() + " smelting and "
                + cm.size() + " compacting rules.");
    }

    public FuelDef fuel(String id) {
        return id == null ? null : fuels.get(id);
    }

    public UpgradeDef upgrade(String id) {
        return id == null ? null : upgrades.get(id);
    }

    public Collection<FuelDef> fuels() {
        return fuels.values();
    }

    public Collection<UpgradeDef> upgrades() {
        return upgrades.values();
    }

    public UpgradePreset preset(String id) {
        return id == null ? null : presets.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<UpgradePreset> presets() {
        return presets.values();
    }

    public Material smelt(Material m) {
        return smelting.get(m);
    }

    public Compact compact(Material m) {
        return compacting.get(m);
    }
}
