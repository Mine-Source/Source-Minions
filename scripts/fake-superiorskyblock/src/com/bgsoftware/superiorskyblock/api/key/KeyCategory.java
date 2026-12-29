package com.bgsoftware.superiorskyblock.api.key;

import com.bgsoftware.superiorskyblock.api.island.IslandFlag;
import com.bgsoftware.superiorskyblock.api.island.IslandPrivilege;

public final class KeyCategory {
    private final String name;
    public KeyCategory(String name) { this.name = name; }
    public enum Action { BREAK, PLACE, INTERACT }
    public IslandPrivilege getRequiredPrivilege(Action action) {
        return switch (action) {
            case BREAK -> IslandPrivilege.getByName("Break");
            case PLACE -> IslandPrivilege.getByName("Build");
            case INTERACT -> IslandPrivilege.getByName("CHEST_ACCESS");
        };
    }
    public IslandFlag getRequiredFlag(Action action) { return null; }
    public String getName() { return name; }
}
