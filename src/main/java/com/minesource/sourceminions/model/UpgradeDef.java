package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.Set;

/** categories empty = all categories. group null = no exclusivity rule. */
public record UpgradeDef(String id, String name, Material material, Set<Category> categories,
                         int minTier, String group, Effects effects) {

    public boolean allows(Category c) {
        return categories.isEmpty() || categories.contains(c);
    }
}
