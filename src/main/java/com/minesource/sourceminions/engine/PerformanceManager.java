package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;

/**
 * Adaptive budget. Estimates TPS from the spacing of scheduler runs, shrinks the work budget
 * immediately when the server struggles and lets it recover gradually afterwards.
 * Also keeps the metrics shown by /minions admin perf.
 */
public final class PerformanceManager {

    private final SourceMinionsPlugin plugin;
    private double factor = 1.0;
    private double tps = 20.0;
    private long lastRunNanos;

    // metrics
    private long runs;
    private long totalActions;
    private long totalCatchups;
    private double avgMs;
    private double maxMs;
    private double lastMs;
    private int lastActions;
    private int backlog;
    private long deferredHeavy;

    public PerformanceManager(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public void beginRun() {
        Settings s = plugin.settings();
        long nowN = System.nanoTime();
        if (lastRunNanos != 0 && s.adaptive) {
            double dtMs = (nowN - lastRunNanos) / 1_000_000.0;
            double expected = 50.0 * s.intervalTicks;
            double sample = Math.min(20.0, 20.0 * expected / Math.max(1.0, dtMs));
            tps = tps * 0.9 + sample * 0.1;
            double target;
            if (tps >= s.tpsLow) {
                target = 1.0;
            } else if (tps <= s.tpsCritical) {
                target = s.minFactor;
            } else {
                target = s.minFactor + (1.0 - s.minFactor) * (tps - s.tpsCritical) / Math.max(0.01, s.tpsLow - s.tpsCritical);
            }
            if (target < factor) {
                factor = target;
            } else {
                double dtSec = dtMs / 1000.0;
                factor = Math.min(target, factor + s.recoverPerSecond * dtSec);
            }
        } else if (!s.adaptive) {
            factor = 1.0;
        }
        lastRunNanos = nowN;
    }

    public void endRun(double ms, int actions, int catchups, int backlogNow) {
        runs++;
        totalActions += actions;
        totalCatchups += catchups;
        lastMs = ms;
        avgMs = avgMs == 0 ? ms : avgMs * 0.98 + ms * 0.02;
        maxMs = Math.max(maxMs * 0.999, ms);
        lastActions = actions;
        backlog = backlogNow;
    }

    public void heavyDeferred() {
        deferredHeavy++;
    }

    public double factor() {
        return factor;
    }

    public double tps() {
        return tps;
    }

    public boolean heavyAllowed() {
        return factor >= plugin.settings().heavySuspendBelow;
    }

    public boolean cosmeticsAllowed() {
        return factor >= plugin.settings().cosmeticsSuspendBelow;
    }

    public long runs() {
        return runs;
    }

    public long totalActions() {
        return totalActions;
    }

    public long totalCatchups() {
        return totalCatchups;
    }

    public double avgMs() {
        return avgMs;
    }

    public double maxMs() {
        return maxMs;
    }

    public double lastMs() {
        return lastMs;
    }

    public int lastActions() {
        return lastActions;
    }

    public int backlog() {
        return backlog;
    }

    public long deferredHeavy() {
        return deferredHeavy;
    }
}
