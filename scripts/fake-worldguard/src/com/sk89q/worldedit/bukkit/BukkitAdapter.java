package com.sk89q.worldedit.bukkit;

public final class BukkitAdapter {
    private BukkitAdapter() { }
    public static com.sk89q.worldedit.util.Location adapt(org.bukkit.Location location) {
        return new com.sk89q.worldedit.util.Location(location);
    }
}
