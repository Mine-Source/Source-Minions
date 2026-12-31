package com.minesource.sourceminions.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Loads a bundled YAML file: copies it on first run, falls back to the jar copy if the user file is broken. */
public final class ConfigFiles {

    private ConfigFiles() {
    }

    public static YamlConfiguration load(JavaPlugin plugin, String name) {
        File f = new File(plugin.getDataFolder(), name);
        if (!f.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.load(f);
        } catch (Exception ex) {
            plugin.getLogger().severe("Could not read " + name + " (" + ex.getMessage()
                    + "). Using the bundled defaults until the file is fixed.");
            cfg = bundled(plugin, name);
        }
        YamlConfiguration defaults = bundled(plugin, name);
        cfg.setDefaults(defaults);
        return cfg;
    }

    /**
     * Validates every existing user-editable YAML file before a reload mutates live services.
     * Missing files are left to the normal loader, which creates bundled defaults.
     */
    public static void validateAll(JavaPlugin plugin) throws IOException, org.bukkit.configuration.InvalidConfigurationException {
        File dir = plugin.getDataFolder();
        List<String> files = new ArrayList<>(List.of("config.yml", "storage.yml", "performance.yml",
                "minion-types.yml", "fuels.yml", "upgrades.yml", "recipes.yml", "economy.yml"));
        File[] languages = dir.listFiles((d, n) -> n.startsWith("messages-") && n.endsWith(".yml"));
        if (languages != null) {
            for (File language : languages) files.add(language.getName());
        }
        for (String name : files) {
            File file = new File(dir, name);
            if (!file.isFile()) continue;
            YamlConfiguration parsed = new YamlConfiguration();
            parsed.load(file);
        }
    }

    private static YamlConfiguration bundled(JavaPlugin plugin, String name) {
        YamlConfiguration y = new YamlConfiguration();
        try (InputStream in = plugin.getResource(name)) {
            if (in != null) {
                y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (Exception ex) {
            plugin.getLogger().severe("Bundled resource " + name + " is unreadable: " + ex.getMessage());
        }
        return y;
    }
}
