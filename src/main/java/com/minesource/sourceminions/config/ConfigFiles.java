package com.minesource.sourceminions.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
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
