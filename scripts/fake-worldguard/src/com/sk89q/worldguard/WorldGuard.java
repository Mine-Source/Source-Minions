package com.sk89q.worldguard;

import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;

public final class WorldGuard {
    private static final WorldGuard INSTANCE = new WorldGuard();
    private final WorldGuardPlatform platform = new WorldGuardPlatform();
    private WorldGuard() { }
    public static WorldGuard getInstance() { return INSTANCE; }
    public WorldGuardPlatform getPlatform() { return platform; }
}
