package com.sk89q.worldguard.protection.managers;

import com.sk89q.worldguard.protection.regions.RegionQuery;

public final class RegionContainer {
    public RegionQuery createQuery() { return new RegionQuery(); }
}
