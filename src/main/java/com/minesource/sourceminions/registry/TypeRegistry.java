package com.minesource.sourceminions.registry;

import com.minesource.sourceminions.model.Category;
import com.minesource.sourceminions.model.ResourceDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** Minion type catalogue loaded from minion-types.yml. New types need no code. */
public final class TypeRegistry {

    private volatile Map<String, TypeDef> types = Map.of();

    public void load(YamlConfiguration y, Logger log) {
        load(y, log, false);
    }

    /** Strict staged load used by /minions reload: reject the whole catalog instead of silently skipping entries. */
    public void loadStrict(YamlConfiguration y, Logger log) {
        load(y, log, true);
    }

    private void load(YamlConfiguration y, Logger log, boolean strict) {
        Map<String, TypeDef> next = new LinkedHashMap<>();
        ConfigurationSection cats = y.getConfigurationSection("categories");
        ConfigurationSection ts = y.getConfigurationSection("types");
        if (strict && ts == null) {
            throw new IllegalArgumentException("minion-types.yml: missing 'types' section");
        }
        if (strict) {
            validateCategoryTables(cats);
        }
        if (ts != null) {
            for (String id : ts.getKeys(false)) {
                ConfigurationSection s = ts.getConfigurationSection(id);
                if (s == null || !s.getBoolean("enabled", true)) {
                    continue;
                }
                try {
                    if (strict) {
                        validateNumericTables(s, "types." + id);
                    }
                    next.put(id.toLowerCase(Locale.ROOT), parse(id.toLowerCase(Locale.ROOT), s, cats));
                } catch (Exception ex) {
                    if (strict) {
                        throw new IllegalArgumentException("minion-types.yml: types." + id + ": " + ex.getMessage(), ex);
                    }
                    log.warning("Minion type '" + id + "' skipped: " + ex.getMessage());
                }
            }
        }
        if (strict && next.isEmpty()) {
            throw new IllegalArgumentException("minion-types.yml: no enabled, valid minion types");
        }
        types = next;
        log.info("Loaded " + next.size() + " minion types.");
    }

    /** Reject malformed numeric tier tables before Bukkit's getIntegerList/getDoubleList can silently drop entries. */
    private static void validateCategoryTables(ConfigurationSection categories) {
        if (categories == null) {
            throw new IllegalArgumentException("minion-types.yml: missing 'categories' section");
        }
        for (String id : categories.getKeys(false)) {
            ConfigurationSection section = categories.getConfigurationSection(id);
            if (section == null) {
                throw new IllegalArgumentException("minion-types.yml: categories." + id + " must be a section");
            }
            if (Category.parse(id, null) == null) {
                throw new IllegalArgumentException("minion-types.yml: unknown category '" + id + "'");
            }
            validateNumericTables(section, "categories." + id);
        }
    }

    private static void validateNumericTables(ConfigurationSection section, String path) {
        validateNumericList(section, "delays", false, 0.1, 3600.0, path + ".delays");
        validateNumericList(section, "storage", true, 1.0, 10000.0, path + ".storage");
        validateNumericList(section, "costs", true, 1.0, 1_000_000_000.0, path + ".costs");
    }

    private static void validateNumericList(ConfigurationSection section, String key,
                                            boolean wholeNumbers, double min, double max, String path) {
        if (!section.contains(key)) {
            return;
        }
        Object raw = section.get(key);
        if (!(raw instanceof List<?> values)) {
            throw new IllegalArgumentException("minion-types.yml: " + path + " must be a list of numbers");
        }
        for (int i = 0; i < values.size(); i++) {
            Object value = values.get(i);
            if (!(value instanceof Number number)) {
                throw new IllegalArgumentException("minion-types.yml: " + path + "[" + i + "] must be numeric");
            }
            double numeric = number.doubleValue();
            if (!Double.isFinite(numeric) || numeric < min || numeric > max
                    || (wholeNumbers && numeric != Math.rint(numeric))) {
                throw new IllegalArgumentException("minion-types.yml: " + path + "[" + i + "] is outside the allowed numeric range");
            }
        }
    }

    private TypeDef parse(String id, ConfigurationSection s, ConfigurationSection cats) {
        Category cat = Category.parse(s.getString("category"), null);
        if (cat == null) {
            throw new IllegalArgumentException("invalid category");
        }
        ConfigurationSection tpl = cats == null ? null : cats.getConfigurationSection(cat.name());
        double[] delays = doubles(s.getDoubleList("delays"), tpl == null ? null : tpl.getDoubleList("delays"));
        int[] storage = ints(s.getIntegerList("storage"), tpl == null ? null : tpl.getIntegerList("storage"));
        int[] costs = ints(s.getIntegerList("costs"), tpl == null ? null : tpl.getIntegerList("costs"));
        if (delays.length == 0 || storage.length == 0) {
            throw new IllegalArgumentException("missing delays/storage tables");
        }

        List<ResourceDef> res = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("resources")) {
            Material mat = Items.material(String.valueOf(m.get("item")), null);
            if (mat == null || mat.isAir()) {
                throw new IllegalArgumentException("unknown or empty resource item " + m.get("item"));
            }
            int min = num(m.get("min"), 1);
            int max = num(m.get("max"), min);
            int weight = num(m.get("weight"), 100);
            if (min < 1 || max < min || weight < 1) {
                throw new IllegalArgumentException("invalid min/max/weight for resource " + mat.name());
            }
            boolean rare = m.get("rare") != null && Boolean.parseBoolean(String.valueOf(m.get("rare")));
            res.add(new ResourceDef(mat, min, max, weight, rare));
        }
        if (res.isEmpty()) {
            throw new IllegalArgumentException("no resources defined");
        }

        Material block = Items.material(s.getString("block"), null);
        if ((cat == Category.MINING || cat == Category.FARMING || cat == Category.FORAGING) && block == null) {
            throw new IllegalArgumentException("'block' is required for " + cat);
        }
        EntityType entity = null;
        if (cat == Category.ANIMAL || cat == Category.COMBAT) {
            try {
                entity = EntityType.valueOf(String.valueOf(s.getString("entity")).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("invalid entity '" + s.getString("entity") + "'");
            }
        }
        Material liquid = null;
        if (cat == Category.FISHING) {
            liquid = Items.material(s.getString("liquid", "WATER"), Material.WATER);
            if (liquid != Material.WATER && liquid != Material.LAVA) {
                throw new IllegalArgumentException("liquid must be WATER or LAVA");
            }
        }
        Set<Material> soil = EnumSet.noneOf(Material.class);
        for (String sm : s.getStringList("soil")) {
            Material m = Items.material(sm, null);
            if (m != null) {
                soil.add(m);
            }
        }
        Material tierItem = Items.material(s.getString("tier-item"), res.get(0).item());
        Material recipeItem = Items.material(s.getString("recipe-item"), tierItem);
        Material icon = Items.material(s.getString("icon"), tierItem);
        Material tool = Items.material(s.getString("tool", tpl == null ? null : tpl.getString("tool")), Material.STICK);
        Color color = parseColor(tpl == null ? null : tpl.getString("color"), s.getString("color"));
        int apc = s.getInt("actions-per-cycle", cat == Category.FISHING ? 1 : 2);
        return new TypeDef(id, s.getString("name", id), cat, icon, s.getString("texture"), block, soil,
                Items.material(s.getString("adjacent"), null), entity, Math.max(1, s.getInt("max-mobs", 3)), liquid,
                Math.max(1, s.getInt("min-liquid", 3)), s.getDouble("xp", 1.0), apc, tool, color, delays, storage,
                costs, tierItem, recipeItem, res);
    }

    private static int num(Object o, int def) {
        return o instanceof Number n ? n.intValue() : def;
    }

    private static double[] doubles(List<Double> own, List<Double> tpl) {
        List<Double> l = own != null && !own.isEmpty() ? own : (tpl == null ? List.of() : tpl);
        double[] a = new double[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = Math.max(0.1, l.get(i));
        }
        return a;
    }

    private static int[] ints(List<Integer> own, List<Integer> tpl) {
        List<Integer> l = own != null && !own.isEmpty() ? own : (tpl == null ? List.of() : tpl);
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = Math.max(0, l.get(i));
        }
        return a;
    }

    private static Color parseColor(String... candidates) {
        for (String c : candidates) {
            if (c == null) {
                continue;
            }
            try {
                String h = c.startsWith("#") ? c.substring(1) : c;
                return Color.fromRGB(Integer.parseInt(h, 16));
            } catch (NumberFormatException ignored) {
                // try next
            }
        }
        return Color.fromRGB(0x888888);
    }

    public TypeDef get(String id) {
        return id == null ? null : types.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<TypeDef> all() {
        return types.values();
    }

    public List<String> ids() {
        return new ArrayList<>(types.keySet());
    }

    public int size() {
        return types.size();
    }
}
