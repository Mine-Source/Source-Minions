package me.angeschossen.lands.api.land;

import org.bukkit.Location;
import org.bukkit.Material;
import me.angeschossen.lands.api.LandsIntegration;
import me.angeschossen.lands.api.flags.type.RoleFlag;
import me.angeschossen.lands.api.player.LandPlayer;

public final class LandWorld {
    public boolean hasRoleFlag(LandPlayer player, Location location, RoleFlag flag, Material material, boolean natural) {
        return switch (flag.getName()) {
            case "BLOCK_BREAK" -> !LandsIntegration.denyBreak;
            case "BLOCK_PLACE" -> !LandsIntegration.denyPlace;
            case "INTERACT_CONTAINER" -> !LandsIntegration.denyContainer;
            default -> true;
        };
    }
}
