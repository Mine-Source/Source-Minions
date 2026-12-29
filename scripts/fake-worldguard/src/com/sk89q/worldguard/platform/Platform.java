package com.sk89q.worldguard.platform;

import com.sk89q.worldguard.protection.managers.RegionContainer;

public final class Platform {
    private final RegionContainer container = new RegionContainer();
    public RegionContainer getRegionContainer() { return container; }
}
