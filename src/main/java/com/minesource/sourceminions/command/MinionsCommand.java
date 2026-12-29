package com.minesource.sourceminions.command;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.gui.AdminMenu;
import com.minesource.sourceminions.gui.CollectionMenu;
import com.minesource.sourceminions.gui.GlobalStatsMenu;
import com.minesource.sourceminions.gui.GuideMenu;
import com.minesource.sourceminions.gui.MainMenu;
import com.minesource.sourceminions.gui.MinionListMenu;
import com.minesource.sourceminions.gui.MinionMenu;
import com.minesource.sourceminions.gui.ProductionMenu;
import com.minesource.sourceminions.gui.RecipeMenu;
import com.minesource.sourceminions.gui.SettingsMenu;
import com.minesource.sourceminions.engine.EconomyService;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.manager.MinionManager.PickupResult;
import com.minesource.sourceminions.manager.MinionOps;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.util.Area;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.StorageDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.bukkit.configuration.file.YamlConfiguration;

/** /minions and all of its sub-commands. Every text comes from the language files (cmd.* keys). */
public final class MinionsCommand implements CommandExecutor, TabCompleter {

    private static final List<String> KINDS = List.of("minion", "fuel", "upgrade", "storage");
    private static final List<String> ADMIN = List.of("menu", "info", "perf", "save", "setslots", "near", "tp", "open", "wake", "stands", "repair", "world", "type");

    private final SourceMinionsPlugin plugin;

    public MinionsCommand(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    // =================================================================== dispatch
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!plugin.isStarted() && !(a.length > 0 && a[0].equalsIgnoreCase("help"))) {
            plugin.lang().send(s, "cmd.loading");
            return true;
        }
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "" -> menu(s, a);
            case "help", "?" -> help(s);
            case "version", "about" -> version(s);
            case "list" -> list(s, a);
            case "stats" -> gui(s, "sourceminions.stats", p -> new GlobalStatsMenu(plugin, p, null).open());
            case "production" -> gui(s, "sourceminions.stats", p -> new ProductionMenu(plugin, p, null).open());
            case "collection" -> gui(s, "sourceminions.collection", p -> new CollectionMenu(plugin, p, null).open());
            case "guide" -> gui(s, "sourceminions.use", p -> new GuideMenu(plugin, p, null).open());
            case "settings" -> gui(s, "sourceminions.use", p -> new SettingsMenu(plugin, p, null).open());
            case "recipes", "recipe" -> recipes(s, a);
            case "language", "lang" -> language(s, a);
            case "trust" -> trust(s, a, true);
            case "untrust" -> trust(s, a, false);
            case "trusted" -> trusted(s);
            case "give" -> give(s, a);
            case "preset" -> preset(s, a);
            case "sell" -> sell(s, a);
            case "reload" -> reload(s);
            case "remove" -> remove(s, a);
            case "admin" -> admin(s, a);
            default -> plugin.lang().send(s, "cmd.unknown");
        }
        return true;
    }

    // =================================================================== helpers
    private interface PlayerAction {
        void run(Player p);
    }

    private boolean allowed(CommandSender s, String perm) {
        if (s.hasPermission(perm)) {
            return true;
        }
        plugin.lang().send(s, "cmd.no-permission");
        return false;
    }

    private void gui(CommandSender s, String perm, PlayerAction action) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        if (allowed(s, perm)) {
            action.run(p);
        }
    }

    private void usage(CommandSender s, String usage) {
        plugin.lang().send(s, "cmd.usage", "usage", usage);
    }

    /** Online player first, then any player known to the data store. */
    private PlayerData dataByName(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return plugin.store().getOrCreate(online.getUniqueId(), online.getName());
        }
        for (PlayerData pd : plugin.store().all()) {
            if (pd.name != null && pd.name.equalsIgnoreCase(name)) {
                return pd;
            }
        }
        return null;
    }

    private Minion findMinion(CommandSender s, String idPart) {
        String q = idPart.toLowerCase(Locale.ROOT);
        Minion found = null;
        for (Minion m : plugin.minions().all()) {
            if (m.id.toString().startsWith(q)) {
                if (found != null) {
                    plugin.lang().send(s, "cmd.id-ambiguous", "id", idPart);
                    return null;
                }
                found = m;
            }
        }
        if (found == null) {
            plugin.lang().send(s, "cmd.id-notfound", "id", idPart);
        }
        return found;
    }

    private static String shortId(Minion m) {
        return m.id.toString().substring(0, 8);
    }

    // =================================================================== player commands
    private void menu(CommandSender s, String[] a) {
        gui(s, "sourceminions.use", p -> new MainMenu(plugin, p).open());
    }

    private void version(CommandSender s) {
        plugin.lang().send(s, "cmd.version",
                "version", plugin.getDescription().getVersion(),
                "server", Bukkit.getName() + " " + Bukkit.getBukkitVersion(),
                "java", System.getProperty("java.version", "unknown"));
        if (s.hasPermission("sourceminions.admin") && plugin.updates() != null
                && plugin.updates().isUpdateAvailable()) {
            plugin.lang().send(s, "cmd.update-available",
                    "current", plugin.getDescription().getVersion(),
                    "latest", plugin.updates().latestVersion());
        }
    }

    private void help(CommandSender s) {
        plugin.lang().sendRaw(s, "cmd.help-header");
        for (String line : plugin.lang().list(plugin.lang().langOf(s), "cmd.help")) {
            s.sendMessage(line);
        }
        if (s.hasPermission("sourceminions.admin") || s.hasPermission("sourceminions.give") || s.hasPermission("sourceminions.reload")) {
            for (String line : plugin.lang().list(plugin.lang().langOf(s), "cmd.help-admin")) {
                s.sendMessage(line);
            }
        }
    }

    private void list(CommandSender s, String[] a) {
        gui(s, "sourceminions.list", p -> {
            if (a.length >= 2 && !a[1].equalsIgnoreCase(p.getName())) {
                if (!allowed(s, "sourceminions.bypass.access")) {
                    return;
                }
                PlayerData pd = dataByName(a[1]);
                if (pd == null) {
                    plugin.lang().send(s, "cmd.player-not-found", "player", a[1]);
                    return;
                }
                new MinionListMenu(plugin, p, pd.uuid, null).open();
                return;
            }
            new MinionListMenu(plugin, p, (com.minesource.sourceminions.gui.Menu) null).open();
        });
    }

    private void recipes(CommandSender s, String[] a) {
        gui(s, "sourceminions.collection", p -> {
            if (a.length >= 2) {
                TypeDef t = plugin.types().get(a[1].toLowerCase(Locale.ROOT));
                if (t == null) {
                    plugin.lang().send(s, "cmd.give-unknown-id", "id", a[1]);
                    return;
                }
                new RecipeMenu(plugin, p, t, null).open();
            } else {
                new CollectionMenu(plugin, p, null).open();
            }
        });
    }

    private void language(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        PlayerData pd = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
        if (a.length < 2) {
            plugin.lang().send(s, "cmd.language-list", "langs", String.join(", ", new java.util.TreeSet<>(plugin.lang().languages())));
            return;
        }
        String code = a[1].toLowerCase(Locale.ROOT);
        if (!plugin.lang().has(code)) {
            plugin.lang().send(s, "cmd.language-invalid", "langs", String.join(", ", new java.util.TreeSet<>(plugin.lang().languages())));
            return;
        }
        pd.lang = code;
        plugin.store().markDirty(pd.uuid);
        plugin.lang().send(s, "cmd.language-set", "lang", code);
    }

    private void trust(CommandSender s, String[] a, boolean add) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        if (!allowed(s, "sourceminions.share")) {
            return;
        }
        if (!plugin.settings().sharingEnabled) {
            plugin.lang().send(s, "cmd.trust-disabled");
            return;
        }
        if (a.length < 2) {
            usage(s, "/minions " + a[0] + " <player>");
            return;
        }
        PlayerData me = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
        PlayerData target = dataByName(a[1]);
        if (target == null) {
            plugin.lang().send(s, "cmd.player-not-found", "player", a[1]);
            return;
        }
        if (target.uuid.equals(p.getUniqueId())) {
            plugin.lang().send(s, "cmd.trust-self");
            return;
        }
        if (add) {
            if (!me.trusted.add(target.uuid)) {
                plugin.lang().send(s, "cmd.trust-already", "player", target.name);
                return;
            }
            plugin.lang().send(s, "cmd.trust-added", "player", target.name);
        } else {
            if (!me.trusted.remove(target.uuid)) {
                plugin.lang().send(s, "cmd.trust-not", "player", target.name);
                return;
            }
            plugin.lang().send(s, "cmd.trust-removed", "player", target.name);
        }
        plugin.store().markDirty(me.uuid);
    }

    private void trusted(CommandSender s) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        PlayerData me = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
        if (me.trusted.isEmpty()) {
            plugin.lang().send(s, "cmd.trusted-empty");
            return;
        }
        List<String> names = new ArrayList<>();
        for (UUID id : me.trusted) {
            PlayerData d = plugin.store().get(id);
            names.add(d != null && d.name != null ? d.name : id.toString().substring(0, 8));
        }
        plugin.lang().send(s, "cmd.trusted-list", "list", String.join(", ", names));
    }

    // =================================================================== give
    private void give(CommandSender s, String[] a) {
        if (!allowed(s, "sourceminions.give")) {
            return;
        }
        if (a.length < 4) {
            usage(s, "/minions give <player> <minion|fuel|upgrade|storage> <id> [tier|amount] [amount]");
            return;
        }
        Player target = Bukkit.getPlayerExact(a[1]);
        if (target == null) {
            plugin.lang().send(s, "cmd.player-not-found", "player", a[1]);
            return;
        }
        String kind = a[2].toLowerCase(Locale.ROOT);
        String id = a[3].toLowerCase(Locale.ROOT);
        Integer first = a.length > 4 ? parseInt(a[4]) : Integer.valueOf(1);
        Integer second = a.length > 5 ? parseInt(a[5]) : Integer.valueOf(1);
        if (first == null || second == null || first < 1 || second < 1) {
            plugin.lang().send(s, "cmd.number-invalid");
            return;
        }
        int given;
        switch (kind) {
            case "minion" -> {
                TypeDef t = plugin.types().get(id);
                if (t == null) {
                    plugin.lang().send(s, "cmd.give-unknown-id", "id", id);
                    return;
                }
                PlayerData pd = plugin.store().getOrCreate(target.getUniqueId(), target.getName());
                int tier = Math.min(first, t.maxTier());
                given = Math.min(second, 16);
                for (int i = 0; i < given; i++) {
                    Minion m = plugin.minions().createStored(pd, t, tier);
                    ItemStack item = plugin.minions().reissue(m);
                    if (item != null) {
                        Items.giveOrDrop(target, item);
                    }
                }
                plugin.store().saveSoon(pd.uuid);
            }
            case "fuel" -> {
                FuelDef f = plugin.items().fuel(id);
                if (f == null) {
                    plugin.lang().send(s, "cmd.give-unknown-id", "id", id);
                    return;
                }
                given = giveStacks(target, plugin.itemFactory().fuel(f), first);
            }
            case "upgrade" -> {
                UpgradeDef u = plugin.items().upgrade(id);
                if (u == null) {
                    plugin.lang().send(s, "cmd.give-unknown-id", "id", id);
                    return;
                }
                given = giveStacks(target, plugin.itemFactory().upgrade(u), first);
            }
            case "storage" -> {
                StorageDef st = plugin.settings().storages.get(id);
                if (st == null) {
                    plugin.lang().send(s, "cmd.give-unknown-id", "id", id);
                    return;
                }
                given = giveStacks(target, plugin.itemFactory().storage(st), first);
            }
            default -> {
                usage(s, "/minions give <player> <minion|fuel|upgrade|storage> <id> [tier|amount] [amount]");
                return;
            }
        }
        plugin.lang().send(s, "cmd.give-ok", "amount", String.valueOf(given), "item", kind + ":" + id, "player", target.getName());
        if (!target.equals(s)) {
            plugin.lang().send(target, "cmd.give-received", "amount", String.valueOf(given), "item", kind + ":" + id);
        }
    }

    private void sell(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.lang().send(sender, "cmd.players-only");
            return;
        }
        if (args.length != 2) {
            usage(sender, "/minions sell <minion-id>");
            return;
        }
        Minion minion = findMinion(sender, args[1]);
        if (minion == null) return;
        EconomyService.SaleResult result = plugin.economy().sell(player, minion);
        switch (result.status()) {
            case OK -> plugin.lang().send(sender, "cmd.sell-success",
                    "items", String.valueOf(result.items()),
                    "gross", String.format(Locale.ROOT, "%.2f", result.gross()),
                    "tax", String.format(Locale.ROOT, "%.2f", result.tax()),
                    "net", String.format(Locale.ROOT, "%.2f", result.net()));
            case DISABLED -> plugin.lang().send(sender, "cmd.sell-disabled");
            case UNAVAILABLE -> plugin.lang().send(sender, "cmd.sell-unavailable");
            case NO_ACCESS -> plugin.lang().send(sender, "ops.NO_ACCESS");
            case NOTHING -> plugin.lang().send(sender, "cmd.sell-nothing");
            case PAYOUT_LIMIT -> plugin.lang().send(sender, "cmd.sell-limit");
            case FAILED -> plugin.lang().send(sender, "cmd.sell-failed");
        }
    }

    private void preset(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.lang().send(sender, "cmd.players-only");
            return;
        }
        if (args.length < 3) {
            usage(sender, "/minions preset <minion-id> <preset-id>");
            return;
        }
        Minion minion = findMinion(sender, args[1]);
        if (minion == null) return;
        MinionOps.Result result = plugin.ops().applyUpgradePreset(player, minion, args[2]);
        if (result == MinionOps.Result.OK) {
            plugin.lang().send(sender, "cmd.preset-applied", "preset", args[2]);
        } else if (result == MinionOps.Result.INVALID_ITEM) {
            plugin.lang().send(sender, "cmd.preset-unknown", "preset", args[2]);
        } else if (result == MinionOps.Result.NOTHING) {
            plugin.lang().send(sender, "cmd.preset-current", "preset", args[2]);
        } else {
            plugin.lang().send(sender, "ops." + result.name());
        }
    }

    private int giveStacks(Player target, ItemStack proto, int amount) {
        int total = Math.min(amount, 2304);
        int left = total;
        while (left > 0) {
            ItemStack part = proto.clone();
            part.setAmount(Math.min(left, 64));
            Items.giveOrDrop(target, part);
            left -= part.getAmount();
        }
        return total;
    }

    private static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    // =================================================================== reload / remove
    private void reload(CommandSender s) {
        if (!allowed(s, "sourceminions.reload")) {
            return;
        }
        try {
            plugin.reloadAll();
            plugin.lang().send(s, "cmd.reloaded");
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Reload failed: " + ex);
            plugin.lang().send(s, "cmd.reload-failed", "error", String.valueOf(ex.getMessage()));
        }
    }

    private void remove(CommandSender s, String[] a) {
        if (a.length >= 2) {
            if (!allowed(s, "sourceminions.remove.admin")) {
                return;
            }
            Minion m = findMinion(s, a[1]);
            if (m == null) {
                return;
            }
            if (!plugin.minions().delete(m, true)) {
                String key;
                if (!m.pendingDrops.isEmpty()) {
                    key = m.placed ? "cmd.remove-pending-drops" : "cmd.remove-pending-stored";
                } else if (!m.placed && !m.vault.isEmpty()) {
                    key = "cmd.remove-pending-stored";
                } else if (m.placed) {
                    org.bukkit.World world = plugin.minions().world(m);
                    key = world == null || m.areaChunks == null || !Area.allLoaded(world, m.areaChunks)
                            ? "cmd.remove-area-unloaded" : "cmd.remove-drop-failed";
                } else {
                    key = "cmd.remove-drop-failed";
                }
                plugin.lang().send(s, key);
                return;
            }
            plugin.lang().send(s, "cmd.remove-deleted", "id", shortId(m));
            return;
        }
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        if (!allowed(s, "sourceminions.use")) {
            return;
        }
        RayTraceResult hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), 6.0, 0.3,
                e -> plugin.stands().isOurStand(e));
        Minion m = hit == null || hit.getHitEntity() == null ? null : plugin.stands().minionOf(hit.getHitEntity());
        if (m == null) {
            plugin.lang().send(s, "cmd.remove-look");
            return;
        }
        if (!plugin.minions().can(p, m, Access.OWNER)) {
            plugin.lang().send(s, "ops.NO_ACCESS");
            return;
        }
        PickupResult r = plugin.minions().pickup(p, m);
        plugin.lang().send(s, r == PickupResult.OK ? "gui.minion.picked-up" : "gui.minion.pickup-noroom");
    }

    // =================================================================== admin
    private void admin(CommandSender s, String[] a) {
        if (!allowed(s, "sourceminions.admin")) {
            return;
        }
        String sub = a.length < 2 ? "info" : a[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu" -> {
                if (s instanceof Player player) new AdminMenu(plugin, player).open();
                else plugin.lang().send(s, "cmd.players-only");
            }
            case "info" -> adminInfo(s, a);
            case "perf" -> adminPerf(s);
            case "save" -> plugin.lang().send(s, "cmd.admin-saved", "n", String.valueOf(plugin.store().flushDirty()));
            case "setslots" -> adminSetSlots(s, a);
            case "near" -> adminNear(s, a);
            case "tp" -> adminTp(s, a);
            case "open" -> adminOpen(s, a);
            case "wake" -> adminWake(s, a);
            case "repair" -> adminRepair(s, a);
            case "world" -> adminWorld(s, a);
            case "type" -> adminType(s, a);
            case "stands" -> {
                int n = 0;
                for (Minion m : plugin.minions().all()) {
                    if (m.placed) {
                        plugin.scheduler().requestStand(m);
                        n++;
                    }
                }
                plugin.lang().send(s, "cmd.admin-stands", "n", String.valueOf(n));
            }
            default -> usage(s, "/minions admin <" + String.join("|", ADMIN) + ">");
        }
    }

    /** Persist an admin edit atomically and roll the file back if the staged reload is rejected. */
    private boolean saveAdminConfig(CommandSender sender, File file, YamlConfiguration yaml) {
        Path target = file.toPath();
        byte[] previous = null;
        boolean existed = Files.exists(target);
        try {
            if (existed) previous = Files.readAllBytes(target);
            writeAdminBytesAtomically(target, yaml.saveToString().getBytes(StandardCharsets.UTF_8));
            plugin.reloadAll();
            return true;
        } catch (Exception ex) {
            try {
                if (existed && previous != null) {
                    writeAdminBytesAtomically(target, previous);
                } else {
                    Files.deleteIfExists(target);
                }
            } catch (IOException rollback) {
                ex.addSuppressed(rollback);
                plugin.getLogger().severe("Could not roll back failed admin config edit at " + target
                        + "; restore the configuration from backup before restarting.");
            }
            plugin.getLogger().warning("Could not apply admin configuration edit: " + ex.getMessage());
            plugin.lang().send(sender, "cmd.reload-failed", "error", String.valueOf(ex.getMessage()));
            return false;
        }
    }

    private static void writeAdminBytesAtomically(Path target, byte[] bytes) throws IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.write(temporary, bytes, java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private YamlConfiguration loadAdminYaml(File file) throws java.io.IOException, org.bukkit.configuration.InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        return yaml;
    }

    /** Safely edits an operator list in config.yml, then applies it through the transactional reload. */
    private void adminWorld(CommandSender sender, String[] args) {
        if (args.length < 3 || args[2].equalsIgnoreCase("list")) {
            var settings = plugin.settings();
            plugin.lang().sendRaw(sender, "cmd.admin-world-list",
                    "enabled", settings.enabledWorlds.isEmpty() ? "all (no allowlist)" : String.join(", ", new java.util.TreeSet<>(settings.enabledWorlds)),
                    "disabled", settings.disabledWorlds.isEmpty() ? "none" : String.join(", ", new java.util.TreeSet<>(settings.disabledWorlds)));
            return;
        }
        if (args.length < 4) {
            usage(sender, "/minions admin world <allow|deny|list> <world>");
            return;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        String world = args[3].trim().toLowerCase(Locale.ROOT);
        if (!world.matches("[a-z0-9_.-]{1,64}")) {
            plugin.lang().send(sender, "cmd.number-invalid");
            return;
        }
        if (!action.equals("allow") && !action.equals("deny")) {
            usage(sender, "/minions admin world <allow|deny|list> <world>");
            return;
        }
        File file = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml;
        try {
            yaml = loadAdminYaml(file);
        } catch (Exception ex) {
            plugin.lang().send(sender, "cmd.reload-failed", "error", String.valueOf(ex.getMessage()));
            return;
        }
        List<String> enabled = new ArrayList<>(yaml.getStringList("minions.enabled-worlds"));
        List<String> disabled = new ArrayList<>(yaml.getStringList("minions.disabled-worlds"));
        if (action.equals("deny")) {
            disabled.removeIf(v -> v.equalsIgnoreCase(world));
            disabled.add(world);
        } else {
            disabled.removeIf(v -> v.equalsIgnoreCase(world));
            if (!enabled.isEmpty() && enabled.stream().noneMatch(v -> v.equalsIgnoreCase(world))) enabled.add(world);
        }
        yaml.set("minions.enabled-worlds", enabled);
        yaml.set("minions.disabled-worlds", disabled);
        try {
            if (!saveAdminConfig(sender, file, yaml)) return;
            plugin.lang().send(sender, "cmd.admin-world-updated", "world", world, "action", action);
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not update world rules: " + ex.getMessage());
            plugin.lang().send(sender, "cmd.reload-failed", "error", String.valueOf(ex.getMessage()));
        }
    }

    /** Type toggles use the existing minion-types.yml enabled flag; active minions prevent disabling their type. */
    private void adminType(CommandSender sender, String[] args) {
        if (args.length < 3 || args[2].equalsIgnoreCase("list")) {
            plugin.lang().send(sender, "cmd.admin-type-list",
                    "types", String.join(", ", new java.util.TreeSet<>(allTypeIds())));
            return;
        }
        if (args.length < 4) {
            usage(sender, "/minions admin type <enable|disable|list> <type>");
            return;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        String id = args[3].toLowerCase(Locale.ROOT);
        if (!action.equals("enable") && !action.equals("disable")) {
            usage(sender, "/minions admin type <enable|disable|list> <type>");
            return;
        }
        File file = new File(plugin.getDataFolder(), "minion-types.yml");
        YamlConfiguration yaml;
        try {
            yaml = loadAdminYaml(file);
        } catch (Exception ex) {
            plugin.lang().send(sender, "cmd.reload-failed", "error", String.valueOf(ex.getMessage()));
            return;
        }
        if (!yaml.isConfigurationSection("types." + id)) {
            plugin.lang().send(sender, "cmd.give-unknown-id", "id", id);
            return;
        }
        if (action.equals("disable")) {
            if (plugin.types().get(id) != null && plugin.types().size() <= 1) {
                plugin.lang().send(sender, "cmd.admin-type-last");
                return;
            }
            boolean inUse = plugin.minions().all().stream().anyMatch(m -> m.typeId.equalsIgnoreCase(id));
            if (inUse) {
                plugin.lang().send(sender, "cmd.admin-type-in-use", "type", id);
                return;
            }
        }
        yaml.set("types." + id + ".enabled", action.equals("enable"));
        try {
            if (!saveAdminConfig(sender, file, yaml)) return;
            plugin.lang().send(sender, "cmd.admin-type-updated", "type", id, "action", action);
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not update minion type: " + ex.getMessage());
            plugin.lang().send(sender, "cmd.reload-failed", "error", String.valueOf(ex.getMessage()));
        }
    }

    private void adminRepair(CommandSender sender, String[] args) {
        if (args.length >= 3) {
            Minion minion = findMinion(sender, args[2]);
            if (minion == null) return;
            boolean changed = plugin.minions().repair(minion);
            if (changed) {
                plugin.lang().send(sender, "cmd.admin-repaired", "n", "1", "id", shortId(minion));
            } else {
                plugin.lang().send(sender, "cmd.admin-repair-none", "id", shortId(minion));
            }
            return;
        }
        int repaired = plugin.minions().repairAll();
        if (repaired == 0) {
            plugin.lang().send(sender, "cmd.admin-repair-none", "id", "all");
        } else {
            plugin.lang().send(sender, "cmd.admin-repaired", "n", String.valueOf(repaired), "id", "all");
        }
    }

    private void adminInfo(CommandSender s, String[] a) {
        if (a.length >= 3) {
            Minion m = findMinion(s, a[2]);
            if (m == null) {
                return;
            }
            TypeDef t = plugin.types().get(m.typeId);
            PlayerData od = plugin.store().get(m.owner);
            for (String line : plugin.lang().list(plugin.lang().langOf(s), "cmd.admin-minion",
                    "id", m.id.toString(), "type", m.typeId, "tier", String.valueOf(m.tier),
                    "owner", od == null ? m.owner.toString() : od.name,
                    "status", plugin.lang().tr(plugin.lang().langOf(s), "status." + m.status.name()),
                    "world", String.valueOf(m.worldName), "x", String.valueOf(m.x), "y", String.valueOf(m.y), "z", String.valueOf(m.z),
                    "placed", String.valueOf(m.placed), "used", String.valueOf(m.vault.used()), "size", String.valueOf(m.vault.size()),
                    "produced", Text.num(m.stats.totalProduced), "pending", Text.num(m.pendingDrops.values().stream().mapToLong(Long::longValue).sum()), "rev", String.valueOf(m.itemRev),
                    "known", String.valueOf(t != null))) {
                s.sendMessage(line);
            }
            return;
        }
        for (String line : plugin.lang().list(plugin.lang().langOf(s), "cmd.admin-info",
                "version", plugin.getDescription().getVersion(), "types", String.valueOf(plugin.types().size()),
                "minions", String.valueOf(plugin.minions().size()), "placed", String.valueOf(plugin.minions().placedTotal()),
                "players", String.valueOf(plugin.store().all().size()), "dirty", String.valueOf(plugin.store().dirtyCount()),
                "files", String.valueOf(plugin.store().filesWritten()))) {
            s.sendMessage(line);
        }
    }

    private void adminPerf(CommandSender s) {
        var perf = plugin.perf();
        for (String line : plugin.lang().list(plugin.lang().langOf(s), "cmd.admin-perf",
                "factor", Text.pct(perf.factor()), "tps", Text.dec(perf.tps()), "runs", Text.num(perf.runs()),
                "avg", Text.dec(perf.avgMs()), "max", Text.dec(perf.maxMs()), "last", Text.dec(perf.lastMs()),
                "actions", Text.num(perf.totalActions()), "catchups", Text.num(perf.totalCatchups()),
                "queue", String.valueOf(plugin.scheduler().queueSize()), "catchupq", String.valueOf(plugin.scheduler().catchupQueueSize()),
                "standq", String.valueOf(plugin.scheduler().standQueueSize()), "dropq", String.valueOf(plugin.scheduler().dropQueueSize()), "deferred", Text.num(perf.deferredHeavy()),
                "backlog", String.valueOf(perf.backlog()))) {
            s.sendMessage(line);
        }
    }

    private void adminSetSlots(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/minions admin setslots <player> <bonus-slots>");
            return;
        }
        PlayerData pd = dataByName(a[2]);
        Integer n = parseInt(a[3]);
        if (pd == null) {
            plugin.lang().send(s, "cmd.player-not-found", "player", a[2]);
            return;
        }
        if (n == null || n < 0 || n > 1000) {
            plugin.lang().send(s, "cmd.number-invalid");
            return;
        }
        pd.bonusSlots = n;
        plugin.store().markDirty(pd.uuid);
        plugin.lang().send(s, "cmd.admin-slots", "player", String.valueOf(pd.name), "n", String.valueOf(n));
    }

    private void adminNear(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        int radius = a.length >= 3 && parseInt(a[2]) != null ? Math.max(1, Math.min(256, parseInt(a[2]))) : 32;
        World w = p.getWorld();
        Location l = p.getLocation();
        List<Minion> near = new ArrayList<>();
        for (Minion m : plugin.minions().all()) {
            if (m.placed && w.getUID().equals(m.worldId)
                    && Math.abs(m.x - l.getBlockX()) <= radius && Math.abs(m.z - l.getBlockZ()) <= radius && Math.abs(m.y - l.getBlockY()) <= radius) {
                near.add(m);
            }
        }
        if (near.isEmpty()) {
            plugin.lang().send(s, "cmd.admin-none");
            return;
        }
        Collections.sort(near, (x, y) -> Integer.compare(dist2(x, l), dist2(y, l)));
        plugin.lang().send(s, "cmd.admin-near-header", "n", String.valueOf(near.size()), "radius", String.valueOf(radius));
        int shown = 0;
        for (Minion m : near) {
            if (shown++ >= 20) {
                break;
            }
            PlayerData od = plugin.store().get(m.owner);
            plugin.lang().sendRaw(s, "cmd.admin-near-entry", "id", shortId(m), "type", m.typeId, "tier", String.valueOf(m.tier),
                    "owner", od == null ? "?" : String.valueOf(od.name), "x", String.valueOf(m.x), "y", String.valueOf(m.y), "z", String.valueOf(m.z));
        }
    }

    private static int dist2(Minion m, Location l) {
        int dx = m.x - l.getBlockX();
        int dy = m.y - l.getBlockY();
        int dz = m.z - l.getBlockZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private void adminTp(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        if (a.length < 3) {
            usage(s, "/minions admin tp <id>");
            return;
        }
        Minion m = findMinion(s, a[2]);
        World w = m == null ? null : plugin.minions().world(m);
        if (m == null) {
            return;
        }
        if (w == null || !m.placed) {
            plugin.lang().send(s, "cmd.admin-not-placed");
            return;
        }
        p.teleport(new Location(w, m.x + 0.5, m.y + 1, m.z + 0.5));
        plugin.lang().send(s, "cmd.admin-tp", "id", shortId(m));
    }

    private void adminOpen(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "cmd.players-only");
            return;
        }
        if (a.length < 3) {
            usage(s, "/minions admin open <id>");
            return;
        }
        Minion m = findMinion(s, a[2]);
        if (m == null) {
            return;
        }
        if (!m.placed) {
            plugin.lang().send(s, "cmd.admin-not-placed");
            return;
        }
        new MinionMenu(plugin, p, m, null).open();
    }

    private void adminWake(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/minions admin wake <id>");
            return;
        }
        Minion m = findMinion(s, a[2]);
        if (m == null) {
            return;
        }
        if (m.placed) {
            m.paused = false;
            plugin.scheduler().forget(m);     // clears the error counter and any stale queue entry
            plugin.scheduler().wake(m);
        }
        plugin.lang().send(s, "cmd.admin-woke", "id", shortId(m));
    }

    // =================================================================== tab completion
    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            List<String> subs = new ArrayList<>(List.of("help", "version", "list", "stats", "production", "collection", "guide", "settings", "recipes",
                    "language", "trust", "untrust", "trusted", "remove", "preset", "sell"));
            if (s.hasPermission("sourceminions.give")) {
                subs.add("give");
            }
            if (s.hasPermission("sourceminions.reload")) {
                subs.add("reload");
            }
            if (s.hasPermission("sourceminions.admin")) {
                subs.add("admin");
            }
            return filter(subs, a[0]);
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "give" -> {
                if (!s.hasPermission("sourceminions.give")) {
                    return out;
                }
                if (a.length == 2) {
                    return filter(onlineNames(), a[1]);
                }
                if (a.length == 3) {
                    return filter(KINDS, a[2]);
                }
                if (a.length == 4) {
                    return filter(idsOf(a[2]), a[3]);
                }
                if (a.length == 5) {
                    return filter(List.of("1", "2", "3", "4", "5", "8", "11", "16", "32", "64"), a[4]);
                }
            }
            case "list" -> {
                if (a.length == 2 && s.hasPermission("sourceminions.bypass.access")) {
                    return filter(onlineNames(), a[1]);
                }
            }
            case "sell" -> {
                if (a.length == 2) {
                    int n = 0;
                    for (Minion m : plugin.minions().all()) {
                        if (n++ >= 200) break;
                        out.add(shortId(m));
                    }
                    return filter(out, a[1]);
                }
            }
            case "preset" -> {
                if (a.length == 2) {
                    int n = 0;
                    for (Minion m : plugin.minions().all()) {
                        if (n++ >= 200) break;
                        out.add(shortId(m));
                    }
                    return filter(out, a[1]);
                }
                if (a.length == 3) {
                    return filter(plugin.items().presets().stream()
                            .map(com.minesource.sourceminions.model.UpgradePreset::id).toList(), a[2]);
                }
            }
            case "recipes", "recipe" -> {
                if (a.length == 2) {
                    return filter(plugin.types().ids(), a[1]);
                }
            }
            case "language", "lang" -> {
                if (a.length == 2) {
                    return filter(new ArrayList<>(plugin.lang().languages()), a[1]);
                }
            }
            case "trust" -> {
                if (a.length == 2) {
                    return filter(onlineNames(), a[1]);
                }
            }
            case "untrust" -> {
                if (a.length == 2 && s instanceof Player p) {
                    PlayerData pd = plugin.store().get(p.getUniqueId());
                    if (pd != null) {
                        for (UUID id : pd.trusted) {
                            PlayerData d = plugin.store().get(id);
                            if (d != null && d.name != null) {
                                out.add(d.name);
                            }
                        }
                    }
                    return filter(out, a[1]);
                }
            }
            case "admin" -> {
                if (!s.hasPermission("sourceminions.admin")) {
                    return out;
                }
                if (a.length == 4 && a[1].equalsIgnoreCase("type")) {
                    return filter(allTypeIds(), a[3]);
                }
                if (a.length == 2) {
                    return filter(ADMIN, a[1]);
                }
                if (a.length == 3) {
                    switch (a[1].toLowerCase(Locale.ROOT)) {
                        case "setslots" -> {
                            return filter(onlineNames(), a[2]);
                        }
                        case "type" -> { return filter(List.of("enable", "disable", "list"), a[2]); }
                        case "world" -> { return filter(List.of("allow", "deny", "list"), a[2]); }
                        case "tp", "open", "wake", "info", "repair" -> {
                            int n = 0;
                            for (Minion m : plugin.minions().all()) {
                                if (n++ >= 200) {
                                    break;
                                }
                                out.add(shortId(m));
                            }
                            return filter(out, a[2]);
                        }
                        default -> {
                        }
                    }
                }
            }
            default -> {
            }
        }
        return out;
    }

    private List<String> allTypeIds() {
        File file = new File(plugin.getDataFolder(), "minion-types.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        var section = yaml.getConfigurationSection("types");
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    private List<String> idsOf(String kind) {
        return switch (kind.toLowerCase(Locale.ROOT)) {
            case "minion" -> plugin.types().ids();
            case "fuel" -> plugin.items().fuels().stream().map(FuelDef::id).toList();
            case "upgrade" -> plugin.items().upgrades().stream().map(UpgradeDef::id).toList();
            case "storage" -> new ArrayList<>(plugin.settings().storages.keySet());
            default -> List.of();
        };
    }

    private List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        return names;
    }

    private static List<String> filter(List<String> all, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : all) {
            if (s.toLowerCase(Locale.ROOT).startsWith(p)) {
                out.add(s);
            }
        }
        return out;
    }
}
