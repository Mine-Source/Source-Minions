package com.minesource.sourceminions.util;

import org.bukkit.Material;
import org.bukkit.block.Block;

import java.util.EnumSet;
import java.util.Set;

/** Block helpers that only need Spigot API (Block#isReplaceable is Paper-only). */
public final class Blocks {

    private static final Set<Material> REPLACEABLE = EnumSet.noneOf(Material.class);

    static {
        for (String n : new String[]{"SHORT_GRASS", "GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "DEAD_BUSH", "SNOW", "VINE",
                "SEAGRASS", "TALL_SEAGRASS", "FIRE", "SOUL_FIRE", "LIGHT", "GLOW_LICHEN", "HANGING_ROOTS", "WARPED_ROOTS",
                "CRIMSON_ROOTS", "NETHER_SPROUTS", "STRUCTURE_VOID"}) {
            Material m = Material.matchMaterial(n);
            if (m != null) {
                REPLACEABLE.add(m);
            }
        }
    }

    private Blocks() {
    }

    /** Air, liquids and plants a player would replace when placing a block on them. */
    public static boolean replaceable(Block b) {
        Material t = b.getType();
        return t.isAir() || b.isLiquid() || REPLACEABLE.contains(t);
    }
}
