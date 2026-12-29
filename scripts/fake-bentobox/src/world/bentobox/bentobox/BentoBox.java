package world.bentobox.bentobox;

import org.bukkit.plugin.java.JavaPlugin;
import world.bentobox.bentobox.managers.IslandWorldManager;
import world.bentobox.bentobox.managers.IslandsManager;

public final class BentoBox extends JavaPlugin {
    private static BentoBox instance;
    private final IslandsManager islands = new IslandsManager();
    private final IslandWorldManager iwm = new IslandWorldManager();
    public static volatile boolean denyBreak;
    public static volatile boolean denyPlace;
    public static volatile boolean denyContainer;
    public static volatile boolean denyWilderness;

    public static BentoBox getInstance() { return instance; }
    public IslandsManager getIslands() { return islands; }
    public IslandWorldManager getIWM() { return iwm; }

    @Override
    public void onEnable() {
        instance = this;
        denyBreak = denyPlace = denyContainer = denyWilderness = false;
        getLogger().info("Fake BentoBox API fixture enabled for SourceMinions contract tests.");
    }

    @Override
    public void onDisable() {
        if (instance == this) instance = null;
    }
}
