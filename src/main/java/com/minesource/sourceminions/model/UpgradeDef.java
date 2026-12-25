package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.Set;

/** categories empty = all categories; types empty = all minion types. */
public record UpgradeDef(String id, String name, Material material, Set<Category> categories,
                         Set<String> types, int minTier, String group, Effects effects) {

    public boolean allows(Category category, String typeId) {
        boolean categoryAllowed = categories.isEmpty() || categories.contains(category);
        boolean typeAllowed = types.isEmpty() || (typeId != null && types.contains(typeId.toLowerCase(java.util.Locale.ROOT)));
        return categoryAllowed && typeAllowed;
    }
}
