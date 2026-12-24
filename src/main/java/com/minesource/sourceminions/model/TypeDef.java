package com.minesource.sourceminions.model;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.List;
import java.util.Set;

/** Immutable definition of a minion type, loaded from minion-types.yml. */
public final class TypeDef {

    public final String id;
    public final String name;
    public final Category category;
    public final Material icon;
    public final String texture;
    public final Material block;          // MINING / FARMING / FORAGING
    public final Set<Material> soil;      // FARMING / FORAGING (empty = any)
    public final Material adjacent;       // FARMING (optional)
    public final EntityType entity;       // ANIMAL / COMBAT
    public final int maxMobs;
    public final Material liquid;         // FISHING
    public final int minLiquid;
    public final double xpPerAction;
    public final int actionsPerCycle;
    public final Material tool;
    public final Color color;
    public final double[] delays;
    public final int[] storage;
    public final int[] costAmounts;       // amounts for tier 2..N
    public final Material tierItem;
    public final Material recipeItem;
    public final List<ResourceDef> resources;
    public final int totalWeight;

    public TypeDef(String id, String name, Category category, Material icon, String texture, Material block,
                   Set<Material> soil, Material adjacent, EntityType entity, int maxMobs, Material liquid,
                   int minLiquid, double xpPerAction, int actionsPerCycle, Material tool, Color color,
                   double[] delays, int[] storage, int[] costAmounts, Material tierItem, Material recipeItem,
                   List<ResourceDef> resources) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.icon = icon;
        this.texture = texture;
        this.block = block;
        this.soil = soil;
        this.adjacent = adjacent;
        this.entity = entity;
        this.maxMobs = maxMobs;
        this.liquid = liquid;
        this.minLiquid = minLiquid;
        this.xpPerAction = xpPerAction;
        this.actionsPerCycle = Math.max(1, actionsPerCycle);
        this.tool = tool;
        this.color = color;
        this.delays = delays;
        this.storage = storage;
        this.costAmounts = costAmounts;
        this.tierItem = tierItem;
        this.recipeItem = recipeItem;
        this.resources = resources;
        int tw = 0;
        for (ResourceDef r : resources) {
            tw += r.weight();
        }
        this.totalWeight = tw;
    }

    public int maxTier() {
        return Math.max(1, Math.min(delays.length, storage.length));
    }

    public double delaySeconds(int tier) {
        return delays[Math.max(0, Math.min(delays.length - 1, tier - 1))];
    }

    public int slots(int tier) {
        return storage[Math.max(0, Math.min(storage.length - 1, tier - 1))];
    }

    /** Price to reach the given tier (2..maxTier). Null when not upgradable to it. */
    public Cost costTo(int tier) {
        int idx = tier - 2;
        if (tier < 2 || tier > maxTier() || idx >= costAmounts.length) {
            return null;
        }
        return new Cost(tierItem, costAmounts[idx]);
    }

    public double avgAmount() {
        if (totalWeight <= 0) {
            return 0;
        }
        double sum = 0;
        for (ResourceDef r : resources) {
            sum += r.avgAmount() * r.weight();
        }
        return sum / totalWeight;
    }
}
