package me.ryanhamshire.GriefPrevention;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;

import java.util.UUID;

public final class Claim {
    public String checkPermission(UUID player, ClaimPermission permission, Event event) {
        return allowed(permission) ? null : "denied";
    }

    public String checkPermission(Player player, ClaimPermission permission, Event event) {
        return allowed(permission) ? null : "denied";
    }

    private boolean allowed(ClaimPermission permission) {
        return switch (permission) {
            case Build -> !GriefPrevention.denyBuild;
            case Container -> !GriefPrevention.denyContainer;
        };
    }
}
