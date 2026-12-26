package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.util.Area;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.logging.Level;

/** Optional WorldGuard adapter. All checks are read-only and cached per minion. */
public final class ProtectionService {

    private final SourceMinionsPlugin plugin;
    private boolean warningLogged;

    public ProtectionService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean canBuild(Player player, Block block) {
        if (!enabled()) return true;
        try {
            LocalPlayer actor = WorldGuardPlugin.inst().wrapPlayer(player);
            return query().testState(BukkitAdapter.adapt(block.getLocation()), actor, Flags.BUILD);
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    /** Checks all work spots as the owner, including when that owner is offline. */
    public boolean canWork(Minion minion) {
        if (!enabled() || !minion.placed) return true;
        long now = System.currentTimeMillis();
        if (now - minion.lastProtectionCheckAt < plugin.settings().rescanMs) {
            return minion.protectionAllowed;
        }
        minion.lastProtectionCheckAt = now;
        try {
            var world = plugin.minions().world(minion);
            if (world == null) {
                minion.protectionAllowed = false;
                return false;
            }
            if (minion.areaChunks != null && !Area.allLoaded(world, minion.areaChunks)) {
                return true; // Never touch or load an unloaded work-area chunk for a protection query.
            }
            OfflinePlayer offlineOwner = Bukkit.getOfflinePlayer(minion.owner);
            LocalPlayer actor = WorldGuardPlugin.inst().wrapOfflinePlayer(offlineOwner);
            RegionQuery query = query();
            for (int i = 0; i < Area.spotCount(minion.radius); i++) {
                Block block = Area.spot(world, minion, i);
                if (!query.testState(BukkitAdapter.adapt(block.getLocation()), actor, Flags.BUILD)) {
                    minion.protectionAllowed = false;
                    return false;
                }
            }
            minion.protectionAllowed = true;
            return true;
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            minion.protectionAllowed = false;
            return false;
        }
    }

    public boolean canAccessContainer(Minion minion, Block block) {
        if (!enabled()) return true;
        try {
            LocalPlayer actor = WorldGuardPlugin.inst().wrapOfflinePlayer(Bukkit.getOfflinePlayer(minion.owner));
            return query().testState(BukkitAdapter.adapt(block.getLocation()), actor, Flags.CHEST_ACCESS);
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    private boolean enabled() {
        Plugin worldGuard = Bukkit.getPluginManager().getPlugin("WorldGuard");
        return plugin.settings().worldGuardEnabled && worldGuard != null && worldGuard.isEnabled();
    }

    private RegionQuery query() {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    }

    private void warn(Throwable error) {
        if (!warningLogged) {
            warningLogged = true;
            plugin.getLogger().log(Level.WARNING,
                    "WorldGuard protection check failed; automation is blocked to fail safely.", error);
        }
    }
}
