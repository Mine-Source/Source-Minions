package com.minesource.sourceminions;

import com.minesource.sourceminions.command.MinionsCommand;
import com.minesource.sourceminions.config.ConfigFiles;
import com.minesource.sourceminions.config.Lang;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.engine.ActionRunner;
import com.minesource.sourceminions.engine.EconomyService;
import com.minesource.sourceminions.engine.ProtectionService;
import com.minesource.sourceminions.engine.BonusCalculator;
import com.minesource.sourceminions.engine.LogisticsService;
import com.minesource.sourceminions.engine.MinionScheduler;
import com.minesource.sourceminions.engine.OfflineSimulator;
import com.minesource.sourceminions.engine.PerformanceManager;
import com.minesource.sourceminions.engine.ProductionService;
import com.minesource.sourceminions.engine.ProgressionService;
import com.minesource.sourceminions.gui.MenuManager;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.item.Keys;
import com.minesource.sourceminions.item.Signer;
import com.minesource.sourceminions.listener.CraftListener;
import com.minesource.sourceminions.listener.MinionListener;
import com.minesource.sourceminions.listener.PlayerListener;
import com.minesource.sourceminions.listener.WorldListener;
import com.minesource.sourceminions.manager.MinionManager;
import com.minesource.sourceminions.manager.MinionOps;
import com.minesource.sourceminions.manager.StandManager;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.registry.ItemRegistry;
import com.minesource.sourceminions.registry.RecipeManager;
import com.minesource.sourceminions.registry.TypeRegistry;
import com.minesource.sourceminions.storage.DataStore;
import com.minesource.sourceminions.update.VersionChecker;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Set;

/**
 * SourceMinions by MineSource. This class only wires the services together; every rule lives in
 * the service it belongs to (see ARCHITECTURE.md).
 */
public final class SourceMinionsPlugin extends JavaPlugin {

    private Settings settings;
    private Lang lang;
    private TypeRegistry types;
    private ItemRegistry items;
    private Signer signer;
    private ItemFactory itemFactory;
    private BonusCalculator bonuses;
    private ProductionService production;
    private OfflineSimulator simulator;
    private LogisticsService logistics;
    private ProgressionService progression;
    private PerformanceManager perf;
    private ActionRunner runner;
    private StandManager stands;
    private MinionManager minions;
    private MinionOps ops;
    private MinionScheduler scheduler;
    private DataStore store;
    private RecipeManager recipes;
    private MenuManager menus;
    private boolean started;
    private VersionChecker updates;
    private EconomyService economy;
    private ProtectionService protection;

    @Override
    public void onEnable() {
        Keys.init(this);
        settings = Settings.load(this);
        lang = new Lang(this, id -> {
            PlayerData pd = store == null ? null : store.get(id);
            return pd == null ? null : pd.lang;
        });
        lang.load(settings.language, settings.prefix);
        types = new TypeRegistry();
        items = new ItemRegistry();
        loadCatalogs();

        try {
            signer = new Signer(getDataFolder().toPath().resolve("data").resolve("secret.key"));
        } catch (IOException | RuntimeException ex) {
            getLogger().severe("Cannot create or read data/secret.key: " + ex.getMessage() + ". Disabling.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        itemFactory = new ItemFactory(() -> lang, () -> settings, signer);
        bonuses = new BonusCalculator(this);
        production = new ProductionService(this);
        simulator = new OfflineSimulator(this);
        logistics = new LogisticsService(this);
        progression = new ProgressionService(this);
        perf = new PerformanceManager(this);
        runner = new ActionRunner(this);
        stands = new StandManager(this);
        minions = new MinionManager(this);
        ops = new MinionOps(this);
        scheduler = new MinionScheduler(this);
        store = new DataStore(this);
        recipes = new RecipeManager(this);
        menus = new MenuManager(this);
        economy = new EconomyService(this);
        economy.reload();
        protection = new ProtectionService(this);

        recipes.reload();

        Bukkit.getPluginManager().registerEvents(new MinionListener(this), this);
        Bukkit.getPluginManager().registerEvents(new WorldListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PlayerListener(this), this);
        Bukkit.getPluginManager().registerEvents(new CraftListener(this), this);
        Bukkit.getPluginManager().registerEvents(menus, this);
        PluginCommand cmd = getCommand("minions");
        if (cmd != null) {
            MinionsCommand handler = new MinionsCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        store.loadAll(() -> {
            minions.initialize();
            scheduler.start();
            store.startAutosave();
            menus.startRefreshTask();
            for (Player p : Bukkit.getOnlinePlayers()) {
                minions.onJoin(p);
                recipes.discoverFor(p);
            }
            started = true;
            updates = new VersionChecker(this);
            updates.start();
            getLogger().info("SourceMinions ready: " + types.size() + " types, " + minions.size() + " minions.");
        });
    }

    @Override
    public void onDisable() {
        if (updates != null) {
            updates.stop();
        }
        if (scheduler != null) {
            scheduler.stop();
        }
        if (menus != null) {
            menus.shutdown();
        }
        if (stands != null && minions != null) {
            stands.despawnAll();
        }
        if (recipes != null) {
            recipes.unregisterAll();
        }
        if (economy != null) {
            economy.shutdown();
        }
        if (store != null) {
            store.shutdown();
        }
    }

    private void loadCatalogs() {
        try {
            ConfigFiles.validateAll(this);
            Settings.validate(this);
            EconomyService.validate(this);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid configuration: " + ex.getMessage(), ex);
        }
        types.loadStrict(ConfigFiles.load(this, "minion-types.yml"), getLogger());
        items.loadStrict(ConfigFiles.load(this, "fuels.yml"), ConfigFiles.load(this, "upgrades.yml"),
                getLogger(), Set.copyOf(types.ids()));
    }

    /**
     * Safe reload: configuration, translations, catalogs and recipes. Player data, placed minions and their
     * state are untouched. The scheduler interval needs a restart and is kept.
     */
    public void reloadAll() {
        // Parse all editable YAML files before changing any live service. A malformed file
        // must leave the currently working configuration, registries and language intact.
        try {
            ConfigFiles.validateAll(this);
            Settings.validate(this);
            EconomyService.validate(this);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid configuration YAML: " + ex.getMessage(), ex);
        }

        Settings oldSettings = settings;
        Settings nextSettings = Settings.load(this);
        nextSettings.intervalTicks = oldSettings.intervalTicks;

        TypeRegistry nextTypes = new TypeRegistry();
        nextTypes.loadStrict(ConfigFiles.load(this, "minion-types.yml"), getLogger());
        if (nextTypes.size() == 0 && types.size() > 0) {
            throw new IllegalStateException("minion-types.yml produced no valid minion types; previous configuration kept");
        }
        ItemRegistry nextItems = new ItemRegistry();
        nextItems.loadStrict(ConfigFiles.load(this, "fuels.yml"), ConfigFiles.load(this, "upgrades.yml"), getLogger(), Set.copyOf(nextTypes.ids()));
        Lang nextLang = new Lang(this, id -> {
            PlayerData pd = store == null ? null : store.get(id);
            return pd == null ? null : pd.lang;
        });
        nextLang.load(nextSettings.language, nextSettings.prefix);

        // Commit the validated snapshot only after all staged components have loaded.
        Settings previousSettings = settings;
        TypeRegistry previousTypes = types;
        ItemRegistry previousItems = items;
        Lang previousLang = lang;
        settings = nextSettings;
        types = nextTypes;
        items = nextItems;
        lang = nextLang;
        try {
            recipes.reload();
            economy.reload();
            protection.reload();
        } catch (RuntimeException ex) {
            settings = previousSettings;
            types = previousTypes;
            items = previousItems;
            lang = previousLang;
            throw ex;
        }
        if (started) {
            minions.onReload();
            menus.refreshAll();
            for (Player p : Bukkit.getOnlinePlayers()) {
                recipes.discoverFor(p);
            }
        }
    }

    public VersionChecker updates() {
        return updates;
    }

    public EconomyService economy() {
        return economy;
    }

    public ProtectionService protection() {
        return protection;
    }

    public boolean isStarted() {
        return started;
    }

    public Settings settings() {
        return settings;
    }

    public Lang lang() {
        return lang;
    }

    public TypeRegistry types() {
        return types;
    }

    public ItemRegistry items() {
        return items;
    }

    public ItemFactory itemFactory() {
        return itemFactory;
    }

    public BonusCalculator bonuses() {
        return bonuses;
    }

    public ProductionService production() {
        return production;
    }

    public OfflineSimulator simulator() {
        return simulator;
    }

    public LogisticsService logistics() {
        return logistics;
    }

    public ProgressionService progression() {
        return progression;
    }

    public PerformanceManager perf() {
        return perf;
    }

    public ActionRunner runner() {
        return runner;
    }

    public StandManager stands() {
        return stands;
    }

    public MinionManager minions() {
        return minions;
    }

    public MinionOps ops() {
        return ops;
    }

    public MinionScheduler scheduler() {
        return scheduler;
    }

    public DataStore store() {
        return store;
    }

    public RecipeManager recipes() {
        return recipes;
    }

    public MenuManager menus() {
        return menus;
    }
}
