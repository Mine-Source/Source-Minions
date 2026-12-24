package com.minesource.sourceminions.listener;

import com.minesource.sourceminions.SourceMinionsPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Join / quit: wakes the player's minions, unlocks recipes, parks minions of offline owners. */
public final class PlayerListener implements Listener {

    private final SourceMinionsPlugin plugin;

    public PlayerListener(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        if (!plugin.isStarted()) {
            return;                         // the startup callback handles players that are already online
        }
        plugin.minions().onJoin(e.getPlayer());
        plugin.recipes().discoverFor(e.getPlayer());
        if (plugin.updates() != null) {
            plugin.updates().notifyIfAvailable(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        if (plugin.isStarted()) {
            plugin.minions().onQuit(e.getPlayer());
        }
    }
}
