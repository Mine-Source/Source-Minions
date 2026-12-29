package me.ryanhamshire.GriefPrevention;

import org.bukkit.plugin.java.JavaPlugin;

public final class GriefPrevention extends JavaPlugin {
    public static GriefPrevention instance;
    public static volatile boolean denyBuild;
    public static volatile boolean denyContainer;
    public final DataStore dataStore = new DataStore();

    @Override
    public void onEnable() {
        instance = this;
        denyBuild = false;
        denyContainer = false;
        getLogger().info("Fake GriefPrevention API fixture enabled for SourceMinions contract tests.");
    }

    @Override
    public void onDisable() {
        if (instance == this) instance = null;
    }
}
