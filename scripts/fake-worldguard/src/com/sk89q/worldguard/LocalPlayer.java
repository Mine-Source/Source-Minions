package com.sk89q.worldguard;

import java.util.UUID;

public final class LocalPlayer {
    private final UUID uuid;
    public LocalPlayer(UUID uuid) { this.uuid = uuid; }
    public UUID getUniqueId() { return uuid; }
}
