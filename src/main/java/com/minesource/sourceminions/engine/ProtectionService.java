package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.util.Area;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.logging.Level;

/**
 * Optional protection facade. The WorldGuard API is isolated in a separate class and loaded only
 * when that soft dependency is actually enabled.
 */
public final class ProtectionService {

    private final SourceMinionsPlugin plugin;
    private WorldGuardHook worldGuard;
    private boolean warningLogged;

    public ProtectionService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean canBuild(Player player, Block block) {
        if (!enabled()) return true;
        try {
            return hook().canBuild(player, block);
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
        try {
            var world = plugin.minions().world(minion);
            if (world == null) {
                minion.lastProtectionCheckAt = now;
                minion.protectionAllowed = false;
                return false;
            }
            if (minion.areaChunks == null || !Area.allLoaded(world, minion.areaChunks)) {
                return true; // Never touch or load an unloaded work-area chunk for a protection query.
            }
            minion.lastProtectionCheckAt = now;
            WorldGuardHook hook = hook();
            for (int i = 0; i < Area.spotCount(minion.radius); i++) {
                Block block = Area.spot(world, minion, i);
                if (!hook.canBuild(minion.owner, block)) {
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
            return hook().canAccessContainer(minion.owner, block);
        } catch (RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    private boolean enabled() {
        Plugin worldGuard = Bukkit.getPluginManager().getPlugin("WorldGuard");
        return plugin.settings().worldGuardEnabled && worldGuard != null && worldGuard.isEnabled();
    }

    private WorldGuardHook hook() {
        if (worldGuard == null) worldGuard = new WorldGuardHook();
        return worldGuard;
    }

    private void warn(Throwable error) {
        if (!warningLogged) {
            warningLogged = true;
            plugin.getLogger().log(Level.WARNING,
                    "WorldGuard protection check failed; automation is blocked to fail safely.", error);
        }
    }
}
