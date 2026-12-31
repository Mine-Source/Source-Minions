package me.angeschossen.lands.api.player;

import java.util.UUID;

public final class LandPlayer {
    private final UUID uuid;
    public LandPlayer(UUID uuid) { this.uuid = uuid; }
    public UUID getUniqueId() { return uuid; }
}
