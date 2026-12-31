package com.bgsoftware.superiorskyblock.fake;

import org.bukkit.plugin.java.JavaPlugin;

public final class SuperiorSkyblockPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI.reset();
        getLogger().info("Fake SuperiorSkyblock2 API fixture enabled for SourceMinions contract tests.");
    }
}
