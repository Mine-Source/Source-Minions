package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.behavior.Outcome;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * THE central scheduler. One repeating Bukkit task drives every minion through a priority queue
 * ordered by due time, within a per-run budget (cost units + milliseconds) that PerformanceManager
 * shrinks and restores. There is no per-minion task anywhere in the plugin.
 */
public final class MinionScheduler implements Runnable {

    private record Entry(long key, long seq, Minion minion, int version, long due) {
    }

    private static final long OFFLINE_OWNER_PENALTY_MS = 5_000L;
    private static final int MAX_ERRORS = 5;

    private final SourceMinionsPlugin plugin;
    private final PriorityQueue<Entry> heap = new PriorityQueue<>(Comparator.comparingLong(Entry::key).thenComparingLong(Entry::seq));
    private final ArrayDeque<Minion> catchupQueue = new ArrayDeque<>();
    private final ArrayDeque<Minion> dropQueue = new ArrayDeque<>();
    private final Set<UUID> catchupPending = new HashSet<>();
    private final Set<UUID> dropPending = new HashSet<>();
    private final Set<Minion> standQueue = new LinkedHashSet<>();
    private final Map<UUID, Integer> errors = new HashMap<>();
    private final Random rnd = new Random();
    private long seq;
    private BukkitTask task;

    public MinionScheduler(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, 20L, plugin.settings().intervalTicks);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public int queueSize() {
        return heap.size();
    }

    public int catchupQueueSize() {
        return catchupQueue.size();
    }

    public int dropQueueSize() {
        return dropQueue.size();
    }

    public int standQueueSize() {
        return standQueue.size();
    }

    // ------------------------------------------------------------ eligibility

    /** Why the minion cannot work live right now, or null if it can. Never loads anything. */
    public MinionStatus blockReason(Minion m) {
        if (!m.placed) {
            return MinionStatus.IN_ITEM;
        }
        if (m.paused) {
            return MinionStatus.PAUSED;
        }
        World w = Bukkit.getWorld(m.worldId);
        if (w == null) {
            return MinionStatus.UNLOADED;
        }
        if (m.areaChunks == null) {
            m.areaChunks = Area.chunks(m);
        }
        if (!Area.allLoaded(w, m.areaChunks)) {
            return MinionStatus.UNLOADED;
        }
        if (!plugin.settings().workWhileOwnerOffline && Bukkit.getPlayer(m.owner) == null) {
            return MinionStatus.OWNER_OFFLINE;
        }
        return null;
    }

    // ------------------------------------------------------------ public API

    /** Re-evaluates a minion: parks it or (re)activates it, simulating the gap if it was away. */
    public void wake(Minion m) {
        MinionStatus reason = blockReason(m);
        if (reason != null) {
            park(m, reason);
            return;
        }
        if (!m.parked && m.queued) {
            return;
        }
        m.parked = false;
        m.version++;
        m.queued = false;
        long gap = System.currentTimeMillis() - m.lastUpdate;
        if (plugin.settings().offlineEnabled && gap > Math.max(plugin.settings().offlineMinGapMs, 2000L)) {
            requestCatchUp(m);
        } else {
            schedule(m, System.currentTimeMillis() + 1000L + rnd.nextInt(500));
        }
    }

    public void park(Minion m, MinionStatus reason) {
        m.parked = true;
        m.queued = false;
        m.version++;
        if (reason != null) {
            m.status = reason;
        }
        catchupPending.remove(m.id);
        standQueue.remove(m);
    }

    /** Removes every trace of a minion (used when it is picked up or deleted). */
    public void forget(Minion m) {
        park(m, MinionStatus.IN_ITEM);
        errors.remove(m.id);
    }

    public void requestCatchUp(Minion m) {
        if (catchupPending.add(m.id)) {
            catchupQueue.add(m);
        }
    }

    public void requestStand(Minion m) {
        standQueue.add(m);
    }

    /** Queues a minion whose persisted DROP overflow needs another bounded delivery pass. */
    public void requestDropFlush(Minion m) {
        if (m != null && m.placed && dropPending.add(m.id)) {
            dropQueue.add(m);
        }
    }

    private void schedule(Minion m, long due) {
        m.queued = true;
        m.nextDue = due;
        long key = due + (Bukkit.getPlayer(m.owner) != null ? 0L : OFFLINE_OWNER_PENALTY_MS);
        heap.add(new Entry(key, seq++, m, m.version, due));
    }

    // ------------------------------------------------------------------ loop

    @Override
    public void run() {
        try {
            tick();
        } catch (Throwable ex) {
            plugin.getLogger().log(Level.SEVERE, "Scheduler run failed (continuing)", ex);
        }
    }

    private void tick() {
        Settings s = plugin.settings();
        PerformanceManager perf = plugin.perf();
        long startN = System.nanoTime();
        long now = System.currentTimeMillis();
        perf.beginRun();
        double factor = perf.factor();
        int costBudget = Math.max(1, (int) Math.round(s.maxCostPerTick * factor));
        long nsBudget = (long) (s.maxMillisPerTick * factor * 1_000_000.0);
        int spent = 0;
        int actions = 0;
        int catchups = 0;

        // 1) minion visuals (armor stands)
        int spawned = 0;
        Iterator<Minion> si = standQueue.iterator();
        while (si.hasNext() && spawned < s.spawnsPerTick && System.nanoTime() - startN < nsBudget) {
            Minion m = si.next();
            si.remove();
            if (m.placed) {
                plugin.stands().spawn(m);
            }
            spawned++;
        }

        // 2) persisted overflow drops; each job is bounded by storage.yml's per-action budget.
        int dropLimit = Math.max(1, (int) Math.round(s.spawnsPerTick * factor));
        int dropJobs = 0;
        while (!dropQueue.isEmpty() && dropJobs < dropLimit && System.nanoTime() - startN < nsBudget) {
            Minion m = dropQueue.poll();
            dropPending.remove(m.id);
            if (m.placed && !m.pendingDrops.isEmpty()) {
                plugin.production().flushPendingDrops(m);
            }
            dropJobs++;
        }

        // 3) catch-up simulations (offline / unloaded gaps)
        int cuLimit = Math.max(1, (int) Math.round(s.catchupsPerTick * factor));
        while (!catchupQueue.isEmpty() && catchups < cuLimit && System.nanoTime() - startN < nsBudget * 2) {
            Minion m = catchupQueue.poll();
            catchupPending.remove(m.id);
            catchups++;
            try {
                processCatchUp(m, now);
                errors.remove(m.id);
            } catch (RuntimeException ex) {
                fail(m, ex);
                // A failed catch-up must not silently strand an otherwise active minion.
                // Retry with bounded exponential backoff; fail() parks it after MAX_ERRORS.
                if (!m.parked && m.placed && !m.queued) {
                    int attempts = Math.max(1, errors.getOrDefault(m.id, 1));
                    long retryDelay = Math.min(60_000L, 1_000L << Math.min(6, attempts - 1));
                    schedule(m, now + retryDelay);
                }
            }
        }

        // 4) due actions
        while (!heap.isEmpty()) {
            Entry e = heap.peek();
            if (e.key() > now) {
                break;
            }
            if (spent >= costBudget || System.nanoTime() - startN > nsBudget) {
                break;
            }
            heap.poll();
            Minion m = e.minion();
            if (e.version() != m.version || m.parked) {
                continue;
            }
            m.queued = false;
            TypeDef t = plugin.types().get(m.typeId);
            if (t == null) {
                park(m, MinionStatus.PAUSED);
                continue;
            }
            MinionStatus reason = blockReason(m);
            if (reason != null) {
                park(m, reason);
                continue;
            }
            Bonuses b = plugin.bonuses().current(m);
            long delay = plugin.bonuses().delayMs(m, t, b);
            int cost = s.costs.getOrDefault(t.category, 1);

            if (cost > 1 && !perf.heavyAllowed()) {
                m.status = MinionStatus.THROTTLED;
                perf.heavyDeferred();
                schedule(m, now + delay);
                continue;
            }
            long lag = now - e.due();
            if (lag > 2 * delay && s.offlineEnabled) {
                // we fell behind (lag or throttling): account the missed time in closed form
                try {
                    plugin.simulator().catchUp(m, now);
                    plugin.production().flushPendingDrops(m);
                    errors.remove(m.id);
                } catch (RuntimeException ex) {
                    fail(m, ex);
                    if (!m.parked && m.placed && !m.queued) {
                        int attempts = Math.max(1, errors.getOrDefault(m.id, 1));
                        long retryDelay = Math.min(60_000L, 1_000L << Math.min(6, attempts - 1));
                        schedule(m, now + retryDelay);
                    }
                    continue;
                }
                spent += 1;
                schedule(m, now + delay);
                continue;
            }
            Outcome o;
            try {
                o = plugin.runner().act(m, t, now);
                errors.remove(m.id);
            } catch (RuntimeException ex) {
                fail(m, ex);
                // fail() parks the minion after MAX_ERRORS; never enqueue a parked minion again.
                if (!m.parked && m.placed && !m.queued) {
                    int attempts = Math.max(1, errors.getOrDefault(m.id, 1));
                    long retryDelay = Math.min(60_000L, 1_000L << Math.min(6, attempts - 1));
                    schedule(m, now + retryDelay);
                }
                continue;
            }
            spent += cost;
            actions++;
            long next;
            switch (o) {
                case PRODUCED, SETUP -> next = Math.max(e.due() + delay, now + delay / 2);
                case STORAGE_FULL -> next = now + Math.max(delay, 5000L);
                default -> next = now + (rnd.nextDouble() < b.wasteReduction() ? 1000L : Math.max(delay, 3000L));
            }
            schedule(m, next);
        }

        double ms = (System.nanoTime() - startN) / 1_000_000.0;
        perf.endRun(ms, actions, catchups, heap.size());
    }

    private void processCatchUp(Minion m, long now) {
        if (m.parked) {
            return;
        }
        TypeDef t = plugin.types().get(m.typeId);
        MinionStatus reason = blockReason(m);
        if (t == null || reason != null) {
            park(m, reason == null ? MinionStatus.PAUSED : reason);
            return;
        }
        World w = plugin.minions().world(m);
        // refresh the real conditions first (read-only), then account the gap virtually
        plugin.runner().evaluate(m, t, w);
        plugin.simulator().catchUp(m, now);
        plugin.production().flushPendingDrops(m);
        Bonuses b = plugin.bonuses().current(m);
        schedule(m, now + 1000L + rnd.nextInt(500));
        if (b.autoDeposit()) {
            plugin.logistics().flush(m, b, now, true);
        }
    }

    private void fail(Minion m, RuntimeException ex) {
        int n = errors.merge(m.id, 1, Integer::sum);
        plugin.getLogger().log(Level.WARNING, "Minion " + m.id + " (" + m.typeId + ") failed: " + ex, ex);
        if (n >= MAX_ERRORS) {
            plugin.getLogger().severe("Minion " + m.id + " failed " + n + " times and was paused. Check the stack traces above.");
            m.paused = true;
            park(m, MinionStatus.PAUSED);
            errors.remove(m.id);
        }
    }
}
