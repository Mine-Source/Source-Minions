package com.bgsoftware.superiorskyblock.api.wrappers;

import java.util.UUID;

public final class SuperiorPlayer {
    private final UUID uuid;
    public SuperiorPlayer(UUID uuid) { this.uuid = uuid; }
    public UUID getUniqueId() { return uuid; }
}
