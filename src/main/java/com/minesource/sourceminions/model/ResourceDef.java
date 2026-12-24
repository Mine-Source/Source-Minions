package com.minesource.sourceminions.model;

import org.bukkit.Material;

/** One weighted drop of a minion type. */
public record ResourceDef(Material item, int min, int max, int weight, boolean rare) {

    public double avgAmount() {
        return (min + max) / 2.0;
    }
}
