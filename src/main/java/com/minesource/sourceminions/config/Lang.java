package com.minesource.sourceminions.config;

import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Translations. One file per language (messages-xx.yml); every text is editable. */
public final class Lang {

    private final JavaPlugin plugin;
    private final Function<UUID, String> playerLang;
    private final Map<String, Map<String, Object>> bundles = new HashMap<>();
    private final Set<String> languages = new LinkedHashSet<>();
    private String defaultLang = "es";
    private String prefix = "";

    public Lang(JavaPlugin plugin, Function<UUID, String> playerLang) {
        this.plugin = plugin;
        this.playerLang = playerLang;
    }

    public void load(String defaultLang, String prefix) {
        this.defaultLang = defaultLang;
        this.prefix = prefix;
        bundles.clear();
        languages.clear();
        for (String l : new String[]{"es", "en"}) {
            loadOne(l);
        }
        File[] files = plugin.getDataFolder().listFiles((d, n) -> n.startsWith("messages-") && n.endsWith(".yml"));
        if (files != null) {
            for (File f : files) {
                String code = f.getName().substring("messages-".length(), f.getName().length() - 4).toLowerCase();
                if (!bundles.containsKey(code)) {
                    loadOne(code);
                }
            }
        }
        if (!bundles.containsKey(defaultLang)) {
            plugin.getLogger().warning("Language '" + defaultLang + "' not found, using 'es'.");
            this.defaultLang = "es";
        }
    }

    private void loadOne(String code) {
        String file = "messages-" + code + ".yml";
        boolean bundled = plugin.getResource(file) != null;
        if (!bundled && !new File(plugin.getDataFolder(), file).exists()) {
            return;
        }
        YamlConfiguration y = ConfigFiles.load(plugin, file);
        Map<String, Object> flat = new HashMap<>();
        for (String key : y.getKeys(true)) {
            if (y.isConfigurationSection(key)) {
                continue;
            }
            if (y.isList(key)) {
                flat.put(key, new ArrayList<>(y.getStringList(key)));
            } else {
                flat.put(key, y.getString(key));
            }
        }
        // fill keys missing from an outdated user file with the bundled text
        YamlConfiguration def = (YamlConfiguration) y.getDefaults();
        if (def != null) {
            for (String key : def.getKeys(true)) {
                if (def.isConfigurationSection(key) || flat.containsKey(key)) {
                    continue;
                }
                flat.put(key, def.isList(key) ? new ArrayList<>(def.getStringList(key)) : def.getString(key));
            }
        }
        bundles.put(code, flat);
        languages.add(code);
    }

    public Set<String> languages() {
        return languages;
    }

    public String defaultLang() {
        return defaultLang;
    }

    public boolean has(String lang) {
        return bundles.containsKey(lang);
    }

    private Object find(String lang, String key) {
        Map<String, Object> b = bundles.get(lang);
        Object o = b == null ? null : b.get(key);
        if (o == null) {
            b = bundles.get(defaultLang);
            o = b == null ? null : b.get(key);
        }
        if (o == null) {
            b = bundles.get("es");
            o = b == null ? null : b.get(key);
        }
        return o;
    }

    /** Coloured text without prefix. Missing keys render as !key!. */
    public String tr(String lang, String key, String... kv) {
        Object o = find(lang, key);
        if (o == null) {
            return "!" + key + "!";
        }
        String s = o instanceof List<?> l ? String.join("\n", l.stream().map(String::valueOf).toList()) : String.valueOf(o);
        return Text.color(Text.fill(s, kv));
    }

    public List<String> list(String lang, String key, String... kv) {
        Object o = find(lang, key);
        List<String> out = new ArrayList<>();
        if (o == null) {
            out.add("!" + key + "!");
            return out;
        }
        if (o instanceof List<?> l) {
            for (Object e : l) {
                out.add(Text.color(Text.fill(String.valueOf(e), kv)));
            }
        } else {
            out.add(Text.color(Text.fill(String.valueOf(o), kv)));
        }
        return out;
    }

    public String langOf(CommandSender s) {
        if (s instanceof Player p) {
            String l = playerLang.apply(p.getUniqueId());
            if (l != null && bundles.containsKey(l)) {
                return l;
            }
        }
        return defaultLang;
    }

    public String langOf(UUID id) {
        String l = id == null ? null : playerLang.apply(id);
        return l != null && bundles.containsKey(l) ? l : defaultLang;
    }

    public void send(CommandSender s, String key, String... kv) {
        s.sendMessage(Text.color(prefix) + tr(langOf(s), key, kv));
    }

    public void sendRaw(CommandSender s, String key, String... kv) {
        s.sendMessage(tr(langOf(s), key, kv));
    }

    public String typeName(String lang, TypeDef t) {
        Object o = find(lang, "types." + t.id);
        return o == null ? t.name : Text.color(String.valueOf(o));
    }

    /** Item name with per-language override (items.<kind>.<id>) falling back to the configured name. */
    public String itemName(String lang, String kind, String id, String fallback) {
        Object o = find(lang, "items." + kind + "." + id);
        return o == null ? Text.color(fallback) : Text.color(String.valueOf(o));
    }
}
