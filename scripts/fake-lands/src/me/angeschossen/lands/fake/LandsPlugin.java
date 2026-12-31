package me.angeschossen.lands.fake;

import org.bukkit.plugin.java.JavaPlugin;

public final class LandsPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        me.angeschossen.lands.api.LandsIntegration.reset();
        getLogger().info("Fake Lands API fixture enabled for SourceMinions contract tests.");
    }
}
