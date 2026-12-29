package com.sk89q.worldguard.internal.platform;

import com.sk89q.worldguard.protection.regions.RegionContainer;

public final class WorldGuardPlatform {
    private final RegionContainer container = new RegionContainer();
    public RegionContainer getRegionContainer() { return container; }
}
