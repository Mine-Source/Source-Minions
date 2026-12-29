package com.sk89q.worldedit.bukkit;

import org.bukkit.Location;
import com.sk89q.worldedit.util.Location as WorldEditLocation;

public final class BukkitAdapter {
    private BukkitAdapter() { }
    public static WorldEditLocation adapt(Location location) {
        return new WorldEditLocation(location);
    }
}
