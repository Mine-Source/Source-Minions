package com.minesource.sourceminions.registry;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.ConfigFiles;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.StorageDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Registers the configurable crafting recipes (recipes.yml) as plain Bukkit shaped recipes. */
public final class RecipeManager {

    /** A recipe in a form the GUI can display. */
    public record View(String[] shape, Map<Character, Material> ingredients) {
    }

    private final SourceMinionsPlugin plugin;
    private final List<NamespacedKey> registered = new ArrayList<>();
    private final Map<String, View> minionViews = new LinkedHashMap<>();
    private boolean discoverOnJoin = true;

    public RecipeManager(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        for (NamespacedKey k : registered) {
            Bukkit.removeRecipe(k);
        }
        registered.clear();
        minionViews.clear();
        YamlConfiguration y = ConfigFiles.load(plugin, "recipes.yml");
        discoverOnJoin = y.getBoolean("discover-on-join", true);

        if (y.getBoolean("minions.enabled", true)) {
            for (TypeDef t : plugin.types().all()) {
                ConfigurationSection s = y.getConfigurationSection("minions.overrides." + t.id);
                if (s == null) {
                    s = y.getConfigurationSection("minions.categories." + t.category.name());
                }
                if (s == null) {
                    continue;
                }
                ItemStack result = plugin.itemFactory().minion(t, 1, null, 0);
                View v = register("minion_" + t.id, result, s, t.recipeItem);
                if (v != null) {
                    minionViews.put(t.id, v);
                }
            }
        }
        for (FuelDef f : plugin.items().fuels()) {
            ConfigurationSection s = y.getConfigurationSection("fuels." + f.id());
            if (s != null) {
                register("fuel_" + f.id(), plugin.itemFactory().fuel(f), s, null);
            }
        }
        for (UpgradeDef u : plugin.items().upgrades()) {
            ConfigurationSection s = y.getConfigurationSection("upgrades." + u.id());
            if (s != null) {
                register("upgrade_" + u.id(), plugin.itemFactory().upgrade(u), s, null);
            }
        }
        for (StorageDef st : plugin.settings().storages.values()) {
            ConfigurationSection s = y.getConfigurationSection("storages." + st.id());
            if (s != null) {
                register("storage_" + st.id(), plugin.itemFactory().storage(st), s, null);
            }
        }
        plugin.getLogger().info("Registered " + registered.size() + " crafting recipes.");
    }

    private View register(String id, ItemStack result, ConfigurationSection s, Material recipeItem) {
        List<String> shape = s.getStringList("shape");
        ConfigurationSection ing = s.getConfigurationSection("ingredients");
        if (shape.isEmpty() || shape.size() > 3 || ing == null) {
            return null;
        }
        Map<Character, Material> map = new HashMap<>();
        for (String k : ing.getKeys(false)) {
            String val = ing.getString(k, "");
            if (recipeItem != null) {
                val = val.replace("{recipe-item}", recipeItem.name());
            }
            Material m = Items.material(val, null);
            if (m == null || k.length() != 1) {
                plugin.getLogger().warning("Recipe " + id + ": invalid ingredient '" + k + ": " + val + "'");
                return null;
            }
            map.put(k.charAt(0), m);
        }
        for (String row : shape) {
            if (row.length() > 3) {
                plugin.getLogger().warning("Recipe " + id + ": rows must have at most 3 characters");
                return null;
            }
            for (char c : row.toCharArray()) {
                if (c != ' ' && !map.containsKey(c)) {
                    plugin.getLogger().warning("Recipe " + id + ": shape uses undefined ingredient '" + c + "'");
                    return null;
                }
            }
        }
        try {
            NamespacedKey key = new NamespacedKey(plugin, id);
            ShapedRecipe r = new ShapedRecipe(key, result);
            r.shape(shape.toArray(new String[0]));
            for (Map.Entry<Character, Material> e : map.entrySet()) {
                boolean used = false;
                for (String row : shape) {
                    if (row.indexOf(e.getKey()) >= 0) {
                        used = true;
                    }
                }
                if (used) {
                    r.setIngredient(e.getKey(), e.getValue());
                }
            }
            Bukkit.addRecipe(r);
            registered.add(key);
            return new View(shape.toArray(new String[0]), map);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Recipe " + id + " could not be registered: " + ex.getMessage());
            return null;
        }
    }

    public View viewOf(String typeId) {
        return minionViews.get(typeId);
    }

    public void discoverFor(Player p) {
        if (discoverOnJoin && !registered.isEmpty() && p.hasPermission("sourceminions.craft")) {
            p.discoverRecipes(registered);
        }
    }

    public void unregisterAll() {
        for (NamespacedKey k : registered) {
            Bukkit.removeRecipe(k);
        }
        registered.clear();
    }
}
