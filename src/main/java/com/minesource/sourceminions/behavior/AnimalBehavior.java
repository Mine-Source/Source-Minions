package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.TypeDef;
import org.bukkit.entity.Entity;

/** Animals: peaceful adult stand-ins that never breed, so the population is always bounded. */
public final class AnimalBehavior extends MobCycleBehavior {

    public AnimalBehavior(SourceMinionsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected void configure(Entity e, TypeDef t) {
        e.setCustomNameVisible(false);
    }
}
