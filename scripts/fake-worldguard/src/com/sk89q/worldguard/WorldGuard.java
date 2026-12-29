package com.sk89q.worldguard;

import com.sk89q.worldguard.platform.Platform;

public final class WorldGuard {
    private static final WorldGuard INSTANCE = new WorldGuard();
    private final Platform platform = new Platform();
    private WorldGuard() { }
    public static WorldGuard getInstance() { return INSTANCE; }
    public Platform getPlatform() { return platform; }
}
