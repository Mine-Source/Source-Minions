package com.bgsoftware.superiorskyblock.api.island;

public final class IslandPrivilege {
    private final String name;
    private IslandPrivilege(String name) { this.name = name; }
    public static IslandPrivilege getByName(String name) { return new IslandPrivilege(name); }
    public String getName() { return name; }
}
