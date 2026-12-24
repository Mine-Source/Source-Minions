package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Logistics rule of a minion: where its production is sent and what is allowed. */
public final class Destination {

    public enum Type { NONE, DEPOT, MINION, CONTAINER }

    public Type type = Type.NONE;
    public UUID targetMinion;
    public UUID containerWorld;
    public int cx, cy, cz;
    /** true = only listed materials are moved; false = everything except listed ones. */
    public boolean whitelist = false;
    public final Set<Material> filter = EnumSet.noneOf(Material.class);

    public boolean allows(Material m) {
        boolean listed = filter.contains(m);
        return whitelist ? listed : !listed;
    }

    public boolean active() {
        return type != Type.NONE;
    }
}
