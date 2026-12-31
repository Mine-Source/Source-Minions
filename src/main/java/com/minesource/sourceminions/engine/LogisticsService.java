package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Destination;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.Vault;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/**
 * Moves production from a minion to its configured destination (player depot, another minion
 * or a real container). No hoppers involved. Work per call is bounded by max-items-per-transfer.
 */
public final class LogisticsService {

    private final SourceMinionsPlugin plugin;

    public LogisticsService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Sends items if the minion has automatic deposit and a destination.
     * ignoreInterval is used after offline simulation and manual triggers.
     * Returns the number of items moved.
     */
    public int flush(Minion m, Bonuses b, long now, boolean ignoreInterval) {
        Destination d = m.dest;
        if (!d.active() || !b.autoDeposit() || m.vault.isEmpty()) {
            return 0;
        }
        Settings s = plugin.settings();
        if (!ignoreInterval && now - m.lastLogisticsAt < s.logisticsIntervalMs) {
            return 0;
        }
        if (b.depositThreshold() <= 0 || m.vault.fillRatio() * 100.0 < b.depositThreshold()) {
            return 0;
        }
        m.lastLogisticsAt = now;
        return transfer(m, s.logisticsMaxItems);
    }

    /** Moves up to budget items right now, ignoring thresholds (manual "send now" button). */
    public int transfer(Minion m, int budget) {
        Destination d = m.dest;
        int moved = switch (d.type) {
            case DEPOT -> toVault(m, depotOf(m), budget);
            case MINION -> toVault(m, minionVault(m), budget);
            case CONTAINER -> toContainer(m, budget);
            default -> 0;
        };
        if (moved > 0) {
            plugin.store().markDirty(m.owner);
        }
        return moved;
    }

    private Vault depotOf(Minion m) {
        PlayerData pd = plugin.store().get(m.owner);
        return pd == null ? null : pd.depot;
    }

    private Vault minionVault(Minion m) {
        Minion target = m.dest.targetMinion == null ? null : plugin.minions().get(m.dest.targetMinion);
        if (target == null || target == m || !target.owner.equals(m.owner)) {
            return null;
        }
        return target.vault;
    }

    private int toVault(Minion m, Vault target, int budget) {
        if (target == null) {
            return 0;
        }
        int moved = 0;
        Vault src = m.vault;
        for (int i = 0; i < src.size() && budget > 0; i++) {
            ItemStack s = src.get(i);
            if (Items.isEmpty(s) || !m.dest.allows(s.getType())) {
                continue;
            }
            int n = Math.min(s.getAmount(), budget);
            ItemStack part = s.clone();
            part.setAmount(n);
            ItemStack left = target.add(part);
            int done = n - (left == null ? 0 : left.getAmount());
            if (done > 0) {
                shrink(src, i, s, done);
                moved += done;
                budget -= done;
            }
        }
        return moved;
    }

    private int toContainer(Minion m, int budget) {
        Destination d = m.dest;
        if (!plugin.settings().allowContainers || d.containerWorld == null || !d.containerWorld.equals(m.worldId)) {
            return 0;
        }
        World w = Bukkit.getWorld(d.containerWorld);
        if (w == null || !w.isChunkLoaded(d.cx >> 4, d.cz >> 4)) {
            return 0;
        }
        double dist = Math.sqrt(Math.pow(d.cx - m.x, 2) + Math.pow(d.cy - m.y, 2) + Math.pow(d.cz - m.z, 2));
        if (dist > plugin.settings().containerRadius) {
            return 0;
        }
        Block block = w.getBlockAt(d.cx, d.cy, d.cz);
        if (!plugin.protection().canAccessContainer(m, block)) {
            return 0;
        }
        if (!(block.getState() instanceof Container c)) {
            return 0;
        }
        Inventory inv = c.getInventory();
        int moved = 0;
        Vault src = m.vault;
        for (int i = 0; i < src.size() && budget > 0; i++) {
            ItemStack s = src.get(i);
            if (Items.isEmpty(s) || !d.allows(s.getType())) {
                continue;
            }
            int n = Math.min(s.getAmount(), budget);
            ItemStack part = s.clone();
            part.setAmount(n);
            Map<Integer, ItemStack> left = inv.addItem(part);
            int notMoved = left.isEmpty() ? 0 : left.values().iterator().next().getAmount();
            int done = n - notMoved;
            if (done > 0) {
                shrink(src, i, s, done);
                moved += done;
                budget -= done;
            }
        }
        return moved;
    }

    private static void shrink(Vault v, int slot, ItemStack s, int by) {
        if (by >= s.getAmount()) {
            v.set(slot, null);
        } else {
            s.setAmount(s.getAmount() - by);
        }
    }
}
