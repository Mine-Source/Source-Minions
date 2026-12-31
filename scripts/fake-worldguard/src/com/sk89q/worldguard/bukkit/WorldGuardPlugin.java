package com.sk89q.worldguard.bukkit;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import com.sk89q.worldguard.LocalPlayer;

public final class WorldGuardPlugin extends JavaPlugin {
    private static WorldGuardPlugin instance;
    public static volatile boolean denyBuild;
    public static volatile boolean denyChest;
    public static WorldGuardPlugin inst() { return instance; }
    @Override
    public void onEnable() {
        instance = this;
        denyBuild = denyChest = false;
        getLogger().info("Fake WorldGuard API fixture enabled for SourceMinions contract tests.");
    }
    @Override
    public void onDisable() { if (instance == this) instance = null; }
    public LocalPlayer wrapPlayer(Player player) { return new LocalPlayer(player.getUniqueId()); }
    public LocalPlayer wrapOfflinePlayer(OfflinePlayer player) { return new LocalPlayer(player.getUniqueId()); }
}
