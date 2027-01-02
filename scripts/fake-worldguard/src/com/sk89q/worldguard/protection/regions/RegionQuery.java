package com.sk89q.worldguard.protection.regions;

import com.sk89q.worldedit.util.Location;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;

public final class RegionQuery {
    public boolean testState(Location location, LocalPlayer player, StateFlag... flags) {
        for (StateFlag flag : flags) {
            if ("BUILD".equals(flag.getName()) && WorldGuardPlugin.denyBuild) return false;
            if ("CHEST_ACCESS".equals(flag.getName()) && WorldGuardPlugin.denyChest) return false;
        }
        return true;
    }

    /**
     * Minimal fixture equivalent of WorldGuard's build-action precedence:
     * BUILD is required unless the specific action flag overrides it, and an
     * explicit denial for either flag denies the action.
     */
    public boolean testBuild(Location location, LocalPlayer player, StateFlag... flags) {
        return testState(location, player, Flags.BUILD) && testState(location, player, flags);
    }
}
