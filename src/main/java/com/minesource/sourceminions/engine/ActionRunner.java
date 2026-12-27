package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.behavior.AnimalBehavior;
import com.minesource.sourceminions.behavior.Behavior;
import com.minesource.sourceminions.behavior.CombatBehavior;
import com.minesource.sourceminions.behavior.FarmingBehavior;
import com.minesource.sourceminions.behavior.FishingBehavior;
import com.minesource.sourceminions.behavior.ForagingBehavior;
import com.minesource.sourceminions.behavior.MiningBehavior;
import com.minesource.sourceminions.behavior.Outcome;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Category;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.World;

import java.util.EnumMap;
import java.util.Map;

/** Runs one live action: dispatches to the category behavior and does the common bookkeeping. */
public final class ActionRunner {

    private final SourceMinionsPlugin plugin;
    private final Map<Category, Behavior> behaviors = new EnumMap<>(Category.class);

    public ActionRunner(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
        behaviors.put(Category.MINING, new MiningBehavior(plugin));
        behaviors.put(Category.FARMING, new FarmingBehavior(plugin));
        behaviors.put(Category.FORAGING, new ForagingBehavior(plugin));
        behaviors.put(Category.ANIMAL, new AnimalBehavior(plugin));
        behaviors.put(Category.COMBAT, new CombatBehavior(plugin));
        behaviors.put(Category.FISHING, new FishingBehavior(plugin));
    }

    public Behavior behavior(Category c) {
        return behaviors.get(c);
    }

    /** Re-checks the real area of the minion (read only). */
    public boolean evaluate(Minion m, TypeDef t, World w) {
        // Placement and startup recovery can call evaluate before every work-area chunk
        // is loaded. Never inspect blocks in that state: World#getBlockAt may load chunks.
        if (w == null) {
            m.areaOk = false;
            return false;
        }
        if (m.areaChunks == null) {
            m.areaChunks = Area.chunks(m);
        }
        if (!Area.allLoaded(w, m.areaChunks)) {
            m.areaOk = false;
            return false;
        }
        if (!plugin.protection().canWork(m)) {
            m.areaOk = false;
            return false;
        }
        return behaviors.get(t.category).evaluate(m, t, w);
    }

    public Outcome act(Minion m, TypeDef t, long now) {
        Bonuses b = plugin.bonuses().current(m);
        World w = plugin.minions().world(m);
        long delay = plugin.bonuses().delayMs(m, t, b);
        long dt = Math.max(0, Math.min(now - m.lastUpdate, delay * 3));
        MinionStatus prev = m.status;

        Outcome o = plugin.protection().canWork(m)
                ? behaviors.get(t.category).act(m, t, b, w, now) : Outcome.AREA_BLOCKED;
        m.lastUpdate = now;

        switch (o) {
            case PRODUCED, SETUP -> {
                m.status = MinionStatus.WORKING;
                m.areaOk = true;
                m.stats.addActions(1L);
                m.stats.addWorkedMs(dt);
                m.lastActivity = now;
                consumeFuel(m, b, dt);
            }
            case STORAGE_FULL -> {
                m.status = MinionStatus.STORAGE_FULL;
                m.stats.addIdleMs(dt);
            }
            case AREA_BLOCKED -> {
                m.status = MinionStatus.AREA_BLOCKED;
                m.areaOk = false;
                m.stats.addIdleMs(dt);
            }
            case MISSING_REQUIREMENT -> {
                m.status = MinionStatus.MISSING_REQUIREMENT;
                m.areaOk = false;
                m.stats.addIdleMs(dt);
            }
            case ENTITY_LIMIT -> {
                m.status = MinionStatus.ENTITY_LIMIT;
                m.stats.addIdleMs(dt);
            }
        }
        if (o == Outcome.STORAGE_FULL && prev != MinionStatus.STORAGE_FULL) {
            plugin.minions().notifyFull(m);
        }
        if (o == Outcome.PRODUCED) {
            plugin.logistics().flush(m, plugin.bonuses().current(m), now, false);
            plugin.economy().tryAutoSell(m, now);
        }
        if (o.worked()) {
            plugin.store().markDirty(m.owner);
        }
        return o;
    }

    private void consumeFuel(Minion m, Bonuses b, long dt) {
        if (dt <= 0 || m.fuelId == null) {
            return;
        }
        FuelDef f = plugin.items().fuel(m.fuelId);
        if (f == null) {
            return;
        }
        if (f.permanent()) {
            m.stats.addFuelConsumedMs(dt);
            return;
        }
        long used = (long) (dt * b.fuelUse());
        m.fuelRemainingMs -= used;
        m.stats.addFuelConsumedMs(used);
        if (m.fuelRemainingMs <= 0) {
            m.fuelRemainingMs = 0;
            m.fuelId = null;
            m.invalidate();
            m.log("fuel-exhausted");
            plugin.minions().notifyFuelOut(m);
        }
    }
}
