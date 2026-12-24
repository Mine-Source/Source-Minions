package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import org.bukkit.World;

/** Category specific work logic. One instance per category, stateless (state lives in Minion). */
public interface Behavior {

    /** Executes one action on the real world. Only called when the whole area is loaded. */
    Outcome act(Minion m, TypeDef t, Bonuses b, World w, long now);

    /**
     * Fresh evaluation of the area. Updates minion.areaOk and cached counters and
     * returns true when the minion would be able to work. Never changes the world.
     */
    boolean evaluate(Minion m, TypeDef t, World w);
}
