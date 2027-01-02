package com.minesource.sourceminions.engine;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import java.util.UUID;

/** Loaded only when WorldGuard is enabled; keeps its optional API out of the core plugin path. */
final class WorldGuardHook {

    boolean canBuild(Player player, Block block) {
        LocalPlayer actor = WorldGuardPlugin.inst().wrapPlayer(player);
        return query().testState(BukkitAdapter.adapt(block.getLocation()), actor, Flags.BUILD);
    }

    boolean canBuild(UUID owner, Block block) {
        Player online = Bukkit.getPlayer(owner);
        LocalPlayer actor = online == null
                ? WorldGuardPlugin.inst().wrapOfflinePlayer(Bukkit.getOfflinePlayer(owner))
                : WorldGuardPlugin.inst().wrapPlayer(online);
        return query().testState(BukkitAdapter.adapt(block.getLocation()), actor, Flags.BUILD);
    }

    boolean canAccessContainer(UUID owner, Block block) {
        Player online = Bukkit.getPlayer(owner);
        LocalPlayer actor = online == null
                ? WorldGuardPlugin.inst().wrapOfflinePlayer(Bukkit.getOfflinePlayer(owner))
                : WorldGuardPlugin.inst().wrapPlayer(online);
        // Chest access is a build-protection action: inherit BUILD permission for
        // members/owners, while allowing an explicit CHEST_ACCESS DENY/ALLOW override.
        // RegionQuery.testBuild implements WorldGuard's documented precedence rules.
        return query().testBuild(BukkitAdapter.adapt(block.getLocation()), actor, Flags.CHEST_ACCESS);
    }

    private RegionQuery query() {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    }
}
