package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Shared skeleton of the "place a block, then break it" categories (mining, farming, woodcutting).
 * The rules of WHAT may be placed and WHICH requirements apply are supplied by the subclasses,
 * so every category keeps its own conditions.
 *
 * Only blocks recorded in minion.placedMask are ever broken: a minion can never destroy a block
 * it did not place itself.
 */
abstract class BlockCycleBehavior implements Behavior {

    protected final SourceMinionsPlugin plugin;

    BlockCycleBehavior(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Can this spot receive the work block right now? */
    protected abstract boolean canPlace(Block spot, Minion m, TypeDef t);

    /** Category requirement (soil...) present somewhere in the area, even if currently occupied. */
    protected boolean meetsRequirement(Minion m, TypeDef t, World w) {
        return true;
    }

    /** Hook to build the block data (e.g. cocoa facing). */
    protected BlockData blockData(Block spot, TypeDef t) {
        return t.block.createBlockData();
    }

    @Override
    public Outcome act(Minion m, TypeDef t, Bonuses b, World w, long now) {
        boolean wantBreak = m.nextBreak;
        if (wantBreak) {
            Outcome o = tryBreak(m, t, b, w);
            if (o != null) {
                return o;
            }
        }
        Outcome placed = tryPlace(m, t, w);
        if (placed != null) {
            m.nextBreak = true;
            return placed;
        }
        if (!wantBreak) {
            Outcome o = tryBreak(m, t, b, w);
            if (o != null) {
                return o;
            }
        }
        return meetsRequirement(m, t, w) ? Outcome.AREA_BLOCKED : Outcome.MISSING_REQUIREMENT;
    }

    private Outcome tryBreak(Minion m, TypeDef t, Bonuses b, World w) {
        if (m.placedMask == 0) {
            return null;
        }
        if (!plugin.production().hasRoom(m, t, b)) {
            return Outcome.STORAGE_FULL;
        }
        int n = Area.spotCount(m.radius);
        int start = ThreadLocalRandom.current().nextInt(n);
        boolean staleBitsCleared = false;
        for (int i = 0; i < n; i++) {
            int idx = (start + i) % n;
            if ((m.placedMask & (1L << idx)) == 0) {
                continue;
            }
            Block blk = Area.spot(w, m, idx);
            plugin.minions().unregisterWorkBlock(blk);
            m.placedMask &= ~(1L << idx);
            if (blk.getType() != t.block) {
                staleBitsCleared = true;
                continue;   // someone changed it: forget the bit, never touch foreign blocks
            }
            blk.setType(Material.AIR, false);
            plugin.production().harvest(m, t, b, ThreadLocalRandom.current());
            cosmetic(w, blk);
            m.nextBreak = false;
            return Outcome.PRODUCED;
        }
        if (staleBitsCleared) {
            plugin.store().markDirty(m.owner);
        }
        return null;
    }

    private Outcome tryPlace(Minion m, TypeDef t, World w) {
        int n = Area.spotCount(m.radius);
        int start = ThreadLocalRandom.current().nextInt(n);
        for (int i = 0; i < n; i++) {
            int idx = (start + i) % n;
            if ((m.placedMask & (1L << idx)) != 0) {
                continue;
            }
            Block blk = Area.spot(w, m, idx);
            if (!canPlace(blk, m, t)) {
                continue;
            }
            blk.setBlockData(blockData(blk, t), false);
            m.placedMask |= 1L << idx;
            plugin.minions().registerWorkBlock(m, blk);
            cosmetic(w, blk);
            return Outcome.SETUP;
        }
        return null;
    }

    @Override
    public boolean evaluate(Minion m, TypeDef t, World w) {
        int n = Area.spotCount(m.radius);
        boolean any = false;
        boolean staleBitsCleared = false;
        int free = 0;
        for (int idx = 0; idx < n; idx++) {
            Block blk = Area.spot(w, m, idx);
            long bit = 1L << idx;
            if ((m.placedMask & bit) != 0) {
                if (blk.getType() == t.block) {
                    any = true;
                } else {
                    m.placedMask &= ~bit;
                    plugin.minions().unregisterWorkBlock(blk);
                    staleBitsCleared = true;
                }
            } else if (canPlace(blk, m, t)) {
                free++;
            }
        }
        if (staleBitsCleared) {
            plugin.store().markDirty(m.owner);
        }
        m.areaOk = any || free > 0;
        return m.areaOk;
    }

    protected void cosmetic(World w, Block blk) {
        if (plugin.settings().particles && plugin.perf().cosmeticsAllowed()) {
            Location l = blk.getLocation().add(0.5, 0.6, 0.5);
            w.spawnParticle(Particle.CRIT, l, 3, 0.2, 0.2, 0.2, 0.0);
        }
    }
}
