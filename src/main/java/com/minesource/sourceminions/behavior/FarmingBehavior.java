package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;

/**
 * Farming: crops need the right soil under the spot (e.g. farmland, soul sand, sand) and some
 * crops need a neighbouring block (cocoa needs a jungle log). Without soil the minion reports
 * a missing requirement instead of a blocked area.
 */
public final class FarmingBehavior extends BlockCycleBehavior {

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    public FarmingBehavior(SourceMinionsPlugin plugin) {
        super(plugin);
    }

    private boolean soilOk(Block spot, TypeDef t) {
        return t.soil.isEmpty() || t.soil.contains(spot.getRelative(BlockFace.DOWN).getType());
    }

    private BlockFace adjacentFace(Block spot, TypeDef t) {
        if (t.adjacent == null) {
            return null;
        }
        for (BlockFace f : SIDES) {
            if (spot.getRelative(f).getType() == t.adjacent) {
                return f;
            }
        }
        return null;
    }

    @Override
    protected boolean canPlace(Block spot, Minion m, TypeDef t) {
        if (!spot.getType().isAir() || !soilOk(spot, t)) {
            return false;
        }
        return t.adjacent == null || adjacentFace(spot, t) != null;
    }

    @Override
    protected BlockData blockData(Block spot, TypeDef t) {
        BlockData d = t.block.createBlockData();
        BlockFace f = adjacentFace(spot, t);
        if (f != null && d instanceof Directional dir && dir.getFaces().contains(f.getOppositeFace())) {
            // cocoa pods face away from the log they hang on
            dir.setFacing(f.getOppositeFace());
        }
        return d;
    }

    @Override
    protected boolean meetsRequirement(Minion m, TypeDef t, World w) {
        int n = Area.spotCount(m.radius);
        for (int idx = 0; idx < n; idx++) {
            Block blk = Area.spot(w, m, idx);
            if (t.adjacent != null) {
                if (adjacentFace(blk, t) != null) {
                    return true;
                }
            } else if (soilOk(blk, t)) {
                return true;
            }
        }
        return false;
    }
}
