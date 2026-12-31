package com.sk89q.worldedit.util;

public final class Location {
    private final org.bukkit.Location bukkitLocation;
    public Location(org.bukkit.Location location) { this.bukkitLocation = location; }
    public org.bukkit.Location toBukkit() { return bukkitLocation; }
}
