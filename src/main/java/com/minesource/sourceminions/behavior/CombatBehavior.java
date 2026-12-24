package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.TypeDef;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;

/**
 * Combat: hostile stand-ins. They are fire proof (no sunlight burning), have no target and no AI,
 * so they can never attack a player. Heavier category: higher scheduler cost.
 */
public final class CombatBehavior extends MobCycleBehavior {

    public CombatBehavior(SourceMinionsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected void configure(Entity e, TypeDef t) {
        fireProof(e);
        if (e instanceof Mob mob) {
            mob.setTarget(null);
        }
    }
}
