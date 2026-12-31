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
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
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
        YamlConfiguration y = ConfigFiles.load(plugin, "recipes.yml");
        validateAll(y); // validate the candidate before removing any currently working recipe

        List<NamespacedKey> oldKeys = new ArrayList<>(registered);
        Map<NamespacedKey, Recipe> oldRecipes = new LinkedHashMap<>();
        for (NamespacedKey key : oldKeys) {
            Recipe old = Bukkit.getRecipe(key);
            if (old != null) oldRecipes.put(key, old);
        }
        Map<String, View> oldViews = new LinkedHashMap<>(minionViews);
        boolean oldDiscover = discoverOnJoin;

        try {
            for (NamespacedKey key : oldKeys) Bukkit.removeRecipe(key);
            registered.clear();
            minionViews.clear();
            discoverOnJoin = y.getBoolean("discover-on-join", true);

            if (y.getBoolean("minions.enabled", true)) {
                for (TypeDef t : plugin.types().all()) {
                    ConfigurationSection section = y.getConfigurationSection("minions.overrides." + t.id);
                    if (section == null) {
                        section = y.getConfigurationSection("minions.categories." + t.category.name());
                    }
                    if (section == null) continue;
                    ItemStack result = plugin.itemFactory().minion(t, 1, null, 0);
                    View view = register("minion_" + t.id, result, section, t.recipeItem);
                    minionViews.put(t.id, view);
                }
            }
            for (FuelDef fuel : plugin.items().fuels()) {
                ConfigurationSection section = y.getConfigurationSection("fuels." + fuel.id());
                if (section != null) register("fuel_" + fuel.id(), plugin.itemFactory().fuel(fuel), section, null);
            }
            for (UpgradeDef upgrade : plugin.items().upgrades()) {
                ConfigurationSection section = y.getConfigurationSection("upgrades." + upgrade.id());
                if (section != null) register("upgrade_" + upgrade.id(), plugin.itemFactory().upgrade(upgrade), section, null);
            }
            for (StorageDef storage : plugin.settings().storages.values()) {
                ConfigurationSection section = y.getConfigurationSection("storages." + storage.id());
                if (section != null) register("storage_" + storage.id(), plugin.itemFactory().storage(storage), section, null);
            }
            plugin.getLogger().info("Registered " + registered.size() + " crafting recipes.");
        } catch (RuntimeException ex) {
            // Restore the previous recipe set if registration unexpectedly fails midway.
            for (NamespacedKey key : new ArrayList<>(registered)) Bukkit.removeRecipe(key);
            registered.clear();
            for (Map.Entry<NamespacedKey, Recipe> entry : oldRecipes.entrySet()) {
                if (Bukkit.addRecipe(entry.getValue())) {
                    registered.add(entry.getKey());
                } else {
                    plugin.getLogger().severe("Could not restore previous recipe " + entry.getKey());
                }
            }
            minionViews.clear();
            minionViews.putAll(oldViews);
            discoverOnJoin = oldDiscover;
            throw new IllegalStateException("Recipe reload failed; previous recipes were restored where possible: " + ex.getMessage(), ex);
        }
    }

    private void validateAll(YamlConfiguration y) {
        if (y.getBoolean("minions.enabled", true)) {
            for (TypeDef type : plugin.types().all()) {
                ConfigurationSection section = y.getConfigurationSection("minions.overrides." + type.id);
                if (section == null) section = y.getConfigurationSection("minions.categories." + type.category.name());
                if (section != null) validateRecipe("minion_" + type.id, section, type.recipeItem);
            }
        }
        for (FuelDef fuel : plugin.items().fuels()) {
            ConfigurationSection section = y.getConfigurationSection("fuels." + fuel.id());
            if (section != null) validateRecipe("fuel_" + fuel.id(), section, null);
        }
        for (UpgradeDef upgrade : plugin.items().upgrades()) {
            ConfigurationSection section = y.getConfigurationSection("upgrades." + upgrade.id());
            if (section != null) validateRecipe("upgrade_" + upgrade.id(), section, null);
        }
        for (StorageDef storage : plugin.settings().storages.values()) {
            ConfigurationSection section = y.getConfigurationSection("storages." + storage.id());
            if (section != null) validateRecipe("storage_" + storage.id(), section, null);
        }
    }

    private void validateRecipe(String id, ConfigurationSection section, Material recipeItem) {
        List<String> shape = section.getStringList("shape");
        ConfigurationSection ingredients = section.getConfigurationSection("ingredients");
        if (shape.isEmpty() || shape.size() > 3 || ingredients == null || ingredients.getKeys(false).isEmpty()) {
            throw new IllegalArgumentException("recipes.yml: " + id + " needs a 1-3 row shape and ingredients");
        }
        Set<Character> defined = new HashSet<>();
        for (String key : ingredients.getKeys(false)) {
            String value = ingredients.getString(key, "");
            if (recipeItem != null) value = value.replace("{recipe-item}", recipeItem.name());
            Material material = Items.material(value, null);
            if (key.length() != 1 || Character.isWhitespace(key.charAt(0)) || material == null || material.isAir()) {
                throw new IllegalArgumentException("recipes.yml: " + id + " has invalid ingredient '" + key + ": " + value + "'");
            }
            defined.add(key.charAt(0));
        }
        for (String row : shape) {
            if (row.isEmpty() || row.length() > 3 || row.trim().isEmpty()) {
                throw new IllegalArgumentException("recipes.yml: " + id + " rows must contain 1-3 non-space characters");
            }
            for (char symbol : row.toCharArray()) {
                if (symbol != ' ' && !defined.contains(symbol)) {
                    throw new IllegalArgumentException("recipes.yml: " + id + " uses undefined ingredient '" + symbol + "'");
                }
            }
        }
    }

    private View register(String id, ItemStack result, ConfigurationSection section, Material recipeItem) {
        List<String> shape = section.getStringList("shape");
        ConfigurationSection ingredients = section.getConfigurationSection("ingredients");
        Map<Character, Material> map = new HashMap<>();
        for (String key : ingredients.getKeys(false)) {
            String value = ingredients.getString(key, "");
            if (recipeItem != null) value = value.replace("{recipe-item}", recipeItem.name());
            map.put(key.charAt(0), Items.material(value, null));
        }
        NamespacedKey key = new NamespacedKey(plugin, id);
        ShapedRecipe recipe = new ShapedRecipe(key, result);
        recipe.shape(shape.toArray(new String[0]));
        for (Map.Entry<Character, Material> entry : map.entrySet()) {
            boolean used = false;
            for (String row : shape) {
                if (row.indexOf(entry.getKey()) >= 0) used = true;
            }
            if (used) recipe.setIngredient(entry.getKey(), entry.getValue());
        }
        if (!Bukkit.addRecipe(recipe)) {
            throw new IllegalStateException("Bukkit rejected recipe " + id + " (duplicate key or invalid recipe)");
        }
        registered.add(key);
        return new View(shape.toArray(new String[0]), map);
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
