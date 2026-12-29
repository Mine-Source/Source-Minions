package com.bgsoftware.superiorskyblock.api.island;

import java.util.UUID;
import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;

public final class Island {
    public UUID getUniqueId() { return UUID.fromString("22222222-2222-4222-8222-222222222222"); }
    public boolean hasPermission(SuperiorPlayer player, IslandPrivilege privilege) {
        return switch (privilege.getName()) {
            case "Break" -> !SuperiorSkyblockAPI.denyBreak;
            case "Build" -> !SuperiorSkyblockAPI.denyBuild;
            case "CHEST_ACCESS" -> !SuperiorSkyblockAPI.denyChest;
            default -> true;
        };
    }
    public boolean hasSettingsEnabled(IslandFlag flag) { return true; }
}
