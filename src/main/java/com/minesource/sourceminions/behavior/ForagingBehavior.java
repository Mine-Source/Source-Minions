package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/**
 * Woodcutting: saplings need suitable soil AND two blocks of free headroom so there is room for a
 * tree. The minion plants and then fells; logs come from the configured drop table.
 */
public final class ForagingBehavior extends BlockCycleBehavior {

    public ForagingBehavior(SourceMinionsPlugin plugin) {
        super(plugin);
    }

    private boolean soilOk(Block spot, TypeDef t) {
        return t.soil.isEmpty() || t.soil.contains(spot.getRelative(BlockFace.DOWN).getType());
    }

    @Override
    protected boolean canPlace(Block spot, Minion m, TypeDef t) {
        return spot.getType().isAir() && soilOk(spot, t)
                && spot.getRelative(BlockFace.UP).getType().isAir()
                && spot.getRelative(BlockFace.UP, 2).getType().isAir();
    }

    @Override
    protected boolean meetsRequirement(Minion m, TypeDef t, World w) {
        int n = Area.spotCount(m.radius);
        for (int idx = 0; idx < n; idx++) {
            if (soilOk(Area.spot(w, m, idx), t)) {
                return true;
            }
        }
        return false;
    }
}
