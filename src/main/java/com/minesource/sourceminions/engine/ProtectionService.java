package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import org.bukkit.Material;
import com.minesource.sourceminions.util.Area;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.logging.Level;

/**
 * Optional protection facade. Third-party APIs are isolated in lazily loaded adapters and are
 * consulted only when the corresponding plugin is enabled.
 */
public final class ProtectionService {

    private final SourceMinionsPlugin plugin;
    private WorldGuardHook worldGuard;
    private GriefPreventionHook griefPrevention;
    private BentoBoxHook bentoBox;
    private SuperiorSkyblockHook superiorSkyblock;
    private LandsHook lands;
    private boolean warningLogged;

    public ProtectionService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Drops cached third-party API objects after configuration/plugin reloads. */
    public void reload() {
        worldGuard = null;
        griefPrevention = null;
        bentoBox = null;
        superiorSkyblock = null;
        lands = null;
        warningLogged = false;
    }

    public record IslandLookup(String key, boolean failed) { }

    /** Resolves island identity from coordinates only; it never requests a chunk load. */
    public IslandLookup islandAt(org.bukkit.Location location) {
        try {
            if (bentoBoxEnabled()) {
                String key = bentoBox().islandKeyAt(location);
                if (key != null) return new IslandLookup("bentobox:" + key, false);
            }
            if (superiorSkyblockEnabled()) {
                String key = superiorSkyblock().islandKeyAt(location);
                if (key != null) return new IslandLookup("superiorskyblock:" + key, false);
            }
            return new IslandLookup(null, false);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn(ex);
            return new IslandLookup(null, true);
        }
    }

    public boolean canBuild(Player player, Block block) {
        if (!anyEnabled()) return true;
        try {
            if (worldGuardEnabled() && !worldGuard().canBuild(player, block)) return false;
            if (griefPreventionEnabled() && !griefPrevention().canBuild(player, block)) return false;
            if (bentoBoxEnabled() && !bentoBox().canBuild(player, block)) return false;
            if (superiorSkyblockEnabled() && !superiorSkyblock().canPlace(player.getUniqueId(), block)) return false;
            return !landsEnabled() || lands().canPlace(player.getUniqueId(), block);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    /** Checks all work spots as the owner, including when that owner is offline. */
    public boolean canWork(Minion minion) {
        if (!anyEnabled() || !minion.placed) return true;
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
            WorldGuardHook wg = worldGuardEnabled() ? worldGuard() : null;
            GriefPreventionHook gp = griefPreventionEnabled() ? griefPrevention() : null;
            BentoBoxHook bb = bentoBoxEnabled() ? bentoBox() : null;
            SuperiorSkyblockHook ss = superiorSkyblockEnabled() ? superiorSkyblock() : null;
            LandsHook lh = landsEnabled() ? lands() : null;
            TypeDef type = plugin.types().get(minion.typeId);
            if (type == null) {
                minion.protectionAllowed = false;
                return false;
            }
            for (int i = 0; i < Area.spotCount(minion.radius); i++) {
                Block block = Area.spot(world, minion, i);
                Material workMaterial = type.block == null ? block.getType() : type.block;
                if (wg != null && !wg.canBuild(minion.owner, block)) {
                    minion.protectionAllowed = false;
                    return false;
                }
                if (gp != null && !gp.canBuild(minion.owner, block)) {
                    minion.protectionAllowed = false;
                    return false;
                }
                if (bb != null && !bb.canBuild(minion.owner, block)) {
                    minion.protectionAllowed = false;
                    return false;
                }
                if (ss != null && !ss.canWork(minion.owner, block, workMaterial)) {
                    minion.protectionAllowed = false;
                    return false;
                }
                if (lh != null && !lh.canWork(minion.owner, block, workMaterial)) {
                    minion.protectionAllowed = false;
                    return false;
                }
            }
            minion.protectionAllowed = true;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn(ex);
            minion.protectionAllowed = false;
            return false;
        }
    }

    public boolean canAccessContainer(Minion minion, Block block) {
        if (!anyEnabled()) return true;
        try {
            if (worldGuardEnabled() && !worldGuard().canAccessContainer(minion.owner, block)) return false;
            if (griefPreventionEnabled() && !griefPrevention().canAccessContainer(minion.owner, block)) return false;
            if (bentoBoxEnabled() && !bentoBox().canAccessContainer(minion.owner, block)) return false;
            if (superiorSkyblockEnabled() && !superiorSkyblock().canAccessContainer(minion.owner, block)) return false;
            return !landsEnabled() || lands().canAccessContainer(minion.owner, block);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn(ex);
            return false;
        }
    }

    private boolean anyEnabled() {
        return worldGuardEnabled() || griefPreventionEnabled() || bentoBoxEnabled() || superiorSkyblockEnabled() || landsEnabled();
    }

    private boolean worldGuardEnabled() {
        Plugin dependency = Bukkit.getPluginManager().getPlugin("WorldGuard");
        return plugin.settings().worldGuardEnabled && dependency != null && dependency.isEnabled();
    }

    private boolean griefPreventionEnabled() {
        Plugin dependency = Bukkit.getPluginManager().getPlugin("GriefPrevention");
        return plugin.settings().griefPreventionEnabled && dependency != null && dependency.isEnabled();
    }

    private boolean bentoBoxEnabled() {
        Plugin dependency = Bukkit.getPluginManager().getPlugin("BentoBox");
        return plugin.settings().bentoBoxEnabled && dependency != null && dependency.isEnabled();
    }

    private boolean superiorSkyblockEnabled() {
        Plugin dependency = Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2");
        return plugin.settings().superiorSkyblockEnabled && dependency != null && dependency.isEnabled();
    }

    private boolean landsEnabled() {
        Plugin dependency = Bukkit.getPluginManager().getPlugin("Lands");
        return plugin.settings().landsEnabled && dependency != null && dependency.isEnabled();
    }

    private LandsHook lands() throws ReflectiveOperationException {
        if (lands == null) lands = new LandsHook(plugin);
        return lands;
    }

    private WorldGuardHook worldGuard() {
        if (worldGuard == null) worldGuard = new WorldGuardHook();
        return worldGuard;
    }

    private GriefPreventionHook griefPrevention() throws ReflectiveOperationException {
        if (griefPrevention == null) griefPrevention = new GriefPreventionHook();
        return griefPrevention;
    }

    private BentoBoxHook bentoBox() throws ReflectiveOperationException {
        if (bentoBox == null) bentoBox = new BentoBoxHook();
        return bentoBox;
    }

    private SuperiorSkyblockHook superiorSkyblock() throws ReflectiveOperationException {
        if (superiorSkyblock == null) superiorSkyblock = new SuperiorSkyblockHook();
        return superiorSkyblock;
    }

    private void warn(Throwable error) {
        if (!warningLogged) {
            warningLogged = true;
            plugin.getLogger().log(Level.WARNING,
                    "A protection integration check failed; automation is blocked to fail safely.", error);
        }
    }
}
