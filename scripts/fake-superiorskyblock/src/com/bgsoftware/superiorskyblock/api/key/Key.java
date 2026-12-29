package com.bgsoftware.superiorskyblock.api.key;

import org.bukkit.Material;

public final class Key {
    private final Material material;
    private Key(Material material) { this.material = material; }
    public static Key of(Material material) { return new Key(material); }
    public Material getMaterial() { return material; }
}
