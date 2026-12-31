package com.bgsoftware.superiorskyblock.api;

import java.util.UUID;
import org.bukkit.Location;
import com.bgsoftware.superiorskyblock.api.config.SettingsManager;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;

public final class SuperiorSkyblockAPI {
    public static volatile boolean denyBreak;
    public static volatile boolean denyBuild;
    public static volatile boolean denyChest;
    private SuperiorSkyblockAPI() { }
    public static void reset() { denyBreak = denyBuild = denyChest = false; }
    public static Island getIslandAt(Location location) { return new Island(); }
    public static SuperiorPlayer getPlayer(UUID uuid) { return new SuperiorPlayer(uuid); }
    public static SettingsManager getSettings() { return new SettingsManager(); }
}
