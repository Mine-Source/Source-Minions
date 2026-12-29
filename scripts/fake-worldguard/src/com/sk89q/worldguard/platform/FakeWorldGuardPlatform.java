package com.sk89q.worldguard.platform;

import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.regions.RegionContainer;

public final class FakeWorldGuardPlatform implements WorldGuardPlatform {
    private final RegionContainer container = new RegionContainer();
    @Override
    public RegionContainer getRegionContainer() { return container; }
}
