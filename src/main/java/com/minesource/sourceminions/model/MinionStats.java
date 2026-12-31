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

    public void addActions(long amount) {
        actions = saturatingAdd(actions, amount);
    }

    public void addWorkedMs(long amount) {
        workedMs = saturatingAdd(workedMs, amount);
    }

    public void addIdleMs(long amount) {
        idleMs = saturatingAdd(idleMs, amount);
    }

    public void addFuelConsumedMs(long amount) {
        fuelConsumedMs = saturatingAdd(fuelConsumedMs, amount);
    }

    public void addProduced(Material m, long amount, boolean offline) {
        if (amount <= 0) {
            return;
        }
        produced.merge(m, amount, MinionStats::saturatingAdd);
        totalProduced = saturatingAdd(totalProduced, amount);
        if (offline) {
            offlineProduced = saturatingAdd(offlineProduced, amount);
        }
    }

    /** Fraction of tracked time spent working (1.0 when nothing tracked yet). */
    public double efficiency() {
        double worked = Math.max(0L, workedMs);
        double idle = Math.max(0L, idleMs);
        double total = worked + idle;
        return total <= 0.0 ? 1.0 : worked / total;
    }

    private static long saturatingAdd(long current, long amount) {
        long safeCurrent = Math.max(0L, current);
        if (amount <= 0L) {
            return safeCurrent;
        }
        return Long.MAX_VALUE - safeCurrent < amount ? Long.MAX_VALUE : safeCurrent + amount;
    }
}
