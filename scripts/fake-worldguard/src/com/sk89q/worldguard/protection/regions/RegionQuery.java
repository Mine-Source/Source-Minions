package com.sk89q.worldguard.protection.regions;

import com.sk89q.worldedit.util.Location;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.StateFlag;

public final class RegionQuery {
    public boolean testState(Location location, LocalPlayer player, StateFlag... flags) {
        for (StateFlag flag : flags) {
            if ("BUILD".equals(flag.getName()) && WorldGuardPlugin.denyBuild) return false;
            if ("CHEST_ACCESS".equals(flag.getName()) && WorldGuardPlugin.denyChest) return false;
        }
        return true;
    }
}
