package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.World;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Fishing: needs enough liquid (water, or lava for lava fishing) on the layer under the minion.
 * The count is cached and re-scanned at most every cache.area-rescan-seconds, never per action.
 * One catch per action.
 */
public final class FishingBehavior implements Behavior {

    private final SourceMinionsPlugin plugin;

    public FishingBehavior(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Outcome act(Minion m, TypeDef t, Bonuses b, World w, long now) {
        if (now - m.lastScanAt > plugin.settings().rescanMs) {
            scan(m, t, w, now);
        }
        if (m.liquidSpots < t.minLiquid) {
            return Outcome.MISSING_REQUIREMENT;
        }
        if (!plugin.production().hasRoom(m, t, b)) {
            return Outcome.STORAGE_FULL;
        }
        plugin.production().harvest(m, t, b, ThreadLocalRandom.current());
        return Outcome.PRODUCED;
    }

    @Override
    public boolean evaluate(Minion m, TypeDef t, World w) {
        scan(m, t, w, System.currentTimeMillis());
        m.areaOk = m.liquidSpots >= t.minLiquid;
        return m.areaOk;
    }

    private void scan(Minion m, TypeDef t, World w, long now) {
        int n = Area.spotCount(m.radius);
        int count = 0;
        for (int idx = 0; idx < n; idx++) {
            if (Area.spot(w, m, idx, -1).getType() == t.liquid) {
                count++;
            }
        }
        m.liquidSpots = count;
        m.lastScanAt = now;
    }
}
