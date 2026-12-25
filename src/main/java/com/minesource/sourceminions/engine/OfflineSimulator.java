package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.FullPolicy;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.ResourceDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Text;

import java.util.Random;

/**
 * Virtual production for time a minion could not work live (owner away, chunk unloaded,
 * server down or scheduler lag). It is closed-form: the whole gap is turned into a number of
 * cycles and resources are generated in a handful of batches, never action by action.
 *
 * Rules (documented in ARCHITECTURE.md):
 *  - Deterministic: the random source is seeded from the minion id, the last update and the cycle count.
 *  - No duplication: minion.lastUpdate is moved to "now" BEFORE anything is produced.
 *  - The world is never touched. The minion only produces if its last REAL area check was ok
 *    (minion.areaOk), so minions that depend on world state respect their conditions.
 *  - Storage, fuel, upgrades, profile and logistics are respected.
 */
public final class OfflineSimulator {

    private static final int MAX_BATCHES = 8;

    private final SourceMinionsPlugin plugin;

    public OfflineSimulator(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Simulates [lastUpdate, now]. Returns the number of items accepted by the storage. */
    public long catchUp(Minion m, long now) {
        Settings s = plugin.settings();
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null || !m.placed) {
            return 0;
        }
        long raw = now - m.lastUpdate;
        if (raw <= 0) {
            return 0;
        }
        long seedBase = m.lastUpdate;
        m.lastUpdate = now;
        if (!s.offlineEnabled) {
            return 0;
        }
        long elapsed = Math.min(raw, s.offlineMaxMs);
        if (m.paused || !m.areaOk) {
            m.stats.addIdleMs(elapsed);
            return 0;
        }

        BonusCalculator calc = plugin.bonuses();
        Bonuses bf = calc.get(m, true);
        Bonuses bn = calc.get(m, false);
        FuelDef fuel = plugin.items().fuel(m.fuelId);
        boolean fuelOn = calc.fuelActive(m);
        long fuelMs = 0;
        if (fuelOn) {
            fuelMs = fuel.permanent() ? elapsed : Math.min(elapsed, (long) (m.fuelRemainingMs / bf.fuelUse()));
        }
        long plainMs = elapsed - fuelMs;

        double cf = fuelMs / (double) calc.cycleMs(m, t, bf);
        double cp = plainMs / (double) calc.cycleMs(m, t, bn);
        double cycles = m.carryCycles + cf + cp;
        long whole = (long) Math.floor(cycles);
        m.carryCycles = cycles - whole;
        if (whole <= 0) {
            m.stats.addIdleMs(elapsed);
            return 0;
        }
        double share = (cf + cp) <= 0 ? 0 : cf / (cf + cp);
        long wf = (long) Math.floor(whole * share);
        long wp = whole - wf;

        Random rnd = new Random(m.id.getMostSignificantBits() ^ m.id.getLeastSignificantBits() ^ (seedBase * 31L) ^ whole);
        long[] rf = produce(m, t, bf, wf, rnd, now);
        long[] rp = produce(m, t, bn, wp, rnd, now);
        long attempted = saturatingAdd(rf[0], rp[0]);
        long accepted = saturatingAdd(rf[1], rp[1]);

        double ratio = (m.fullPolicy == FullPolicy.STOP && attempted > 0) ? (double) accepted / attempted : 1.0;
        long worked = (long) (elapsed * ratio);
        m.stats.addWorkedMs(worked);
        m.stats.addIdleMs(elapsed - worked);
        m.stats.addActions(saturatingMultiply((long) (whole * ratio), t.actionsPerCycle));

        if (fuelOn && !fuel.permanent()) {
            double fuelRatio = (m.fullPolicy == FullPolicy.STOP && rf[0] > 0) ? (double) rf[1] / rf[0] : 1.0;
            long consumed = (long) (fuelMs * bf.fuelUse() * fuelRatio);
            consumed = Math.min(consumed, m.fuelRemainingMs);
            m.fuelRemainingMs -= consumed;
            m.stats.addFuelConsumedMs(consumed);
            if (m.fuelRemainingMs <= 0) {
                m.fuelId = null;
                m.fuelRemainingMs = 0;
                m.log("fuel-exhausted");
            }
            m.invalidate();
        } else if (fuelOn) {
            m.stats.addFuelConsumedMs(fuelMs);
        }

        if (accepted > 0) {
            m.lastActivity = now;
            m.log("offline:+" + accepted + " (" + Text.duration(elapsed) + ")");
        }
        if (m.fullPolicy == FullPolicy.STOP && ratio < 0.999) {
            m.status = MinionStatus.STORAGE_FULL;
        }
        plugin.store().markDirty(m.owner);
        return accepted;
    }

    private static long saturatingAdd(long current, long amount) {
        long safeCurrent = Math.max(0L, current);
        if (amount <= 0L) return safeCurrent;
        return Long.MAX_VALUE - safeCurrent < amount ? Long.MAX_VALUE : safeCurrent + amount;
    }

    private static long saturatingMultiply(long value, int multiplier) {
        if (value <= 0L || multiplier <= 0) return 0L;
        return value > Long.MAX_VALUE / multiplier ? Long.MAX_VALUE : value * multiplier;
    }

    /** Produces `cycles` harvests in batches. Returns {attempted items, accepted items}. */
    private long[] produce(Minion m, TypeDef t, Bonuses b, long cycles, Random rnd, long now) {
        long attempted = 0;
        long accepted = 0;
        if (cycles <= 0) {
            return new long[]{0, 0};
        }
        double[] p = plugin.production().probabilities(m, t, b);
        double mult = 1.0 + b.outputChance();
        boolean logistics = m.dest.active() && b.autoDeposit();
        int batches = logistics ? (int) Math.min(MAX_BATCHES, Math.max(1, cycles)) : 1;
        long remaining = cycles;
        for (int i = 0; i < batches; i++) {
            long part = i == batches - 1 ? remaining : cycles / batches;
            remaining -= part;
            for (int r = 0; r < p.length; r++) {
                if (p[r] <= 0) {
                    continue;
                }
                ResourceDef res = t.resources.get(r);
                double expected = part * p[r] * res.avgAmount() * mult;
                long amount = (long) Math.floor(expected);
                if (rnd.nextDouble() < expected - amount) {
                    amount++;
                }
                if (amount <= 0) {
                    continue;
                }
                attempted = saturatingAdd(attempted, amount);
                accepted = saturatingAdd(accepted, plugin.production().deliver(m, b, res.item(), amount, true));
            }
            if (logistics) {
                plugin.logistics().flush(m, b, now, true);
            }
        }
        double fraction = attempted > 0 && m.fullPolicy == FullPolicy.STOP ? (double) accepted / attempted : 1.0;
        plugin.progression().addXp(m, cycles * t.xpPerAction * t.actionsPerCycle * b.xpMult() * fraction, rnd);
        return new long[]{attempted, accepted};
    }
}
