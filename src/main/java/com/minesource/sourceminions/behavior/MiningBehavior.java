package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/**
 * Mining: needs free (air) spots. Gravity blocks (sand, gravel) additionally need a solid floor
 * so they never turn into falling entities.
 */
public final class MiningBehavior extends BlockCycleBehavior {

    public MiningBehavior(SourceMinionsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected boolean canPlace(Block spot, Minion m, TypeDef t) {
        if (!spot.getType().isAir()) {
            return false;
        }
        if (t.block.hasGravity()) {
            return spot.getRelative(BlockFace.DOWN).getType().isSolid();
        }
        return true;
    }
}
