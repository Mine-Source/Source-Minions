package com.minesource.sourceminions.engine;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Reflection-only SuperiorSkyblock2 island privilege adapter. */
final class SuperiorSkyblockHook {

    private final Method getIslandAt;
    private final Method islandUniqueId;
    private final Method getPlayer;
    private final Method getPrivilege;
    private final Method hasPermission;
    private final Class<?> playerClass;
    private final Object breakPrivilege;
    private final Object buildPrivilege;
    private final Object chestPrivilege;

    SuperiorSkyblockHook() throws ReflectiveOperationException {
        Plugin plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2");
        if (plugin == null || !plugin.isEnabled()) {
            throw new IllegalStateException("SuperiorSkyblock2 is not enabled");
        }
        ClassLoader loader = plugin.getClass().getClassLoader();
        Class<?> api = Class.forName("com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI", true, loader);
        Class<?> islandClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.Island", true, loader);
        Class<?> privilegeClass = Class.forName(
                "com.bgsoftware.superiorskyblock.api.island.IslandPrivilege", true, loader);
        playerClass = Class.forName(
                "com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer", true, loader);

        getIslandAt = api.getMethod("getIslandAt", Location.class);
        islandUniqueId = islandClass.getMethod("getUniqueId");
        getPlayer = api.getMethod("getPlayer", UUID.class);
        getPrivilege = privilegeClass.getMethod("getByName", String.class);
        hasPermission = islandClass.getMethod("hasPermission", playerClass, privilegeClass);

        breakPrivilege = getPrivilege.invoke(null, "Break");
        buildPrivilege = getPrivilege.invoke(null, "Build");
        chestPrivilege = getPrivilege.invoke(null, "CHEST_ACCESS");
        if (breakPrivilege == null || buildPrivilege == null || chestPrivilege == null) {
            throw new NoSuchMethodException("Required SuperiorSkyblock island privileges are unavailable");
        }
    }

    String islandKeyAt(Location location) throws ReflectiveOperationException {
        Object island = getIslandAt.invoke(null, location);
        if (island == null) return null;
        Object id = islandUniqueId.invoke(island);
        return id == null ? null : id.toString();
    }

    boolean canPlace(UUID owner, Block block) throws ReflectiveOperationException {
        Object island = getIslandAt.invoke(null, block.getLocation());
        if (island == null) return true;
        Object player = getPlayer.invoke(null, owner);
        return player != null && allowed(island, player, buildPrivilege);
    }

    boolean canWork(UUID owner, Block block) throws ReflectiveOperationException {
        Object island = getIslandAt.invoke(null, block.getLocation());
        if (island == null) return true;
        Object player = getPlayer.invoke(null, owner);
        return player != null && allowed(island, player, breakPrivilege) && allowed(island, player, buildPrivilege);
    }

    boolean canAccessContainer(UUID owner, Block block) throws ReflectiveOperationException {
        Object island = getIslandAt.invoke(null, block.getLocation());
        if (island == null) return true;
        Object player = getPlayer.invoke(null, owner);
        return player != null && allowed(island, player, chestPrivilege);
    }

    private boolean allowed(Object island, Object player, Object privilege) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(hasPermission.invoke(island, player, privilege));
    }
}
