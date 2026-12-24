package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.Map;

/** Per-minion counters. Cheap to update, persisted with the minion. */
public final class MinionStats {

    public long actions;
    public long workedMs;
    public long idleMs;
    public long fuelConsumedMs;
    public long totalProduced;
    public long offlineProduced;
    public final Map<Material, Long> produced = new EnumMap<>(Material.class);

    public void addProduced(Material m, long amount, boolean offline) {
        if (amount <= 0) {
            return;
        }
        produced.merge(m, amount, Long::sum);
        totalProduced += amount;
        if (offline) {
            offlineProduced += amount;
        }
    }

    /** Fraction of tracked time spent working (1.0 when nothing tracked yet). */
    public double efficiency() {
        long t = workedMs + idleMs;
        return t <= 0 ? 1.0 : (double) workedMs / t;
    }
}
