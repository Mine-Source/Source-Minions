package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Routes inventory events to menus and enforces the exploit protection: any interaction with a plugin
 * inventory is cancelled FIRST, then only the explicit button actions run.
 */
public final class MenuManager implements Listener {

    private static final long CLICK_COOLDOWN_MS = 90L;

    private final SourceMinionsPlugin plugin;
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final Map<UUID, UUID> linking = new HashMap<>();   // player -> minion waiting for a container to be linked
    private BukkitTask refreshTask;

    public MenuManager(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    void opened(Player p, Menu m) {
        linking.remove(p.getUniqueId());
    }

    // --------------------------------------------------------------- linking
    public void startLinking(Player p, UUID minionId) {
        linking.put(p.getUniqueId(), minionId);
    }

    public UUID linkingMinion(Player p) {
        return linking.get(p.getUniqueId());
    }

    public void stopLinking(Player p) {
        linking.remove(p.getUniqueId());
    }

    // ---------------------------------------------------------------- refresh
    public void startRefreshTask() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Inventory top = p.getOpenInventory().getTopInventory();
                if (top.getHolder() instanceof Menu m && m.live()) {
                    m.refresh();
                }
            }
        }, plugin.settings().menuRefreshTicks, plugin.settings().menuRefreshTicks);
    }

    public void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m) {
                m.refresh();
            }
        }
    }

    public void shutdown() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) {
                p.closeInventory();
            }
        }
    }

    // ----------------------------------------------------------------- events
    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu menu)) {
            return;
        }
        e.setCancelled(true);                       // nothing may ever move by vanilla rules
        if (!(e.getWhoClicked() instanceof Player p) || !p.equals(menu.viewer())) {
            return;
        }
        Inventory clicked = e.getClickedInventory();
        if (clicked == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < CLICK_COOLDOWN_MS) {
            return;                                  // anti double-click / macro spam
        }
        lastClick.put(p.getUniqueId(), now);
        if (clicked.equals(top)) {
            menu.handleClick(e);
        } else if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            menu.handleBottomShift(e);
        }
        p.updateInventory();
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menu m) {
            m.onClose();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastClick.remove(e.getPlayer().getUniqueId());
        linking.remove(e.getPlayer().getUniqueId());
    }
}
