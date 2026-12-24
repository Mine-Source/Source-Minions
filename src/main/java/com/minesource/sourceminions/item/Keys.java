package com.minesource.sourceminions.item;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/** PersistentDataContainer keys. */
public final class Keys {

    public static NamespacedKey KIND;
    public static NamespacedKey ID;
    public static NamespacedKey TIER;
    public static NamespacedKey UID;
    public static NamespacedKey REV;
    public static NamespacedKey SIG;
    /** On armor stands: UUID of the minion it represents. */
    public static NamespacedKey STAND;
    /** On spawned mobs: UUID of the minion that owns them. */
    public static NamespacedKey MOB;

    private Keys() {
    }

    public static void init(Plugin p) {
        KIND = new NamespacedKey(p, "kind");
        ID = new NamespacedKey(p, "id");
        TIER = new NamespacedKey(p, "tier");
        UID = new NamespacedKey(p, "uid");
        REV = new NamespacedKey(p, "rev");
        SIG = new NamespacedKey(p, "sig");
        STAND = new NamespacedKey(p, "stand");
        MOB = new NamespacedKey(p, "mob");
    }
}
