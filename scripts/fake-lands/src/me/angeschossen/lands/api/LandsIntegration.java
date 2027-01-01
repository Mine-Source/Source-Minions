package me.angeschossen.lands.api;

import java.util.UUID;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import me.angeschossen.lands.api.land.LandWorld;
import me.angeschossen.lands.api.player.LandPlayer;

public final class LandsIntegration {
    public static volatile boolean denyBreak;
    public static volatile boolean denyPlace;
    public static volatile boolean denyContainer;
    public static volatile boolean offlineOwner;
    public static void reset() {
        denyBreak = denyPlace = denyContainer = offlineOwner = false;
    }
    public static LandsIntegration of(Plugin plugin) { return new LandsIntegration(); }
    public LandWorld getWorld(World world) { return new LandWorld(); }
    public LandPlayer getLandPlayer(UUID uuid) {
        return offlineOwner ? null : new LandPlayer(uuid);
    }
}
