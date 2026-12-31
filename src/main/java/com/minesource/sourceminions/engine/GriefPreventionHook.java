package com.minesource.sourceminions.engine;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Reflection-only GriefPrevention adapter; instantiated only when that plugin is enabled. */
final class GriefPreventionHook {

    private final Object dataStore;
    private final Class<?> claimClass;
    private final Class<?> permissionClass;
    private final Method getClaimAt;
    private final Method checkPermission;
    private final Method playerCheckPermission;
    private final Object buildPermission;
    private final Object containerPermission;

    @SuppressWarnings({"rawtypes", "unchecked"})
    GriefPreventionHook() throws ReflectiveOperationException {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("GriefPrevention");
        if (plugin == null || !plugin.isEnabled()) {
            throw new IllegalStateException("GriefPrevention is not enabled");
        }
        ClassLoader loader = plugin.getClass().getClassLoader();
        Class<?> gpClass = Class.forName("me.ryanhamshire.GriefPrevention.GriefPrevention", true, loader);
        Object instance = gpClass.getField("instance").get(null);
        dataStore = gpClass.getField("dataStore").get(instance);
        claimClass = Class.forName("me.ryanhamshire.GriefPrevention.Claim", true, loader);
        permissionClass = Class.forName("me.ryanhamshire.GriefPrevention.ClaimPermission", true, loader);
        getClaimAt = dataStore.getClass().getMethod("getClaimAt", Location.class, boolean.class, claimClass);
        checkPermission = claimClass.getMethod("checkPermission", UUID.class, permissionClass,
                org.bukkit.event.Event.class);
        playerCheckPermission = claimClass.getMethod("checkPermission", Player.class, permissionClass,
                org.bukkit.event.Event.class);
        buildPermission = Enum.valueOf((Class) permissionClass, "Build");
        // GriefPrevention 16.18.x names container trust "Inventory"; newer builds
        // expose the same permission as "Container". Resolve both without linking
        // against GP classes so the adapter remains optional and version-tolerant.
        Object resolvedContainerPermission;
        try {
            resolvedContainerPermission = Enum.valueOf((Class) permissionClass, "Container");
        } catch (IllegalArgumentException legacyNameUnavailable) {
            resolvedContainerPermission = Enum.valueOf((Class) permissionClass, "Inventory");
        }
        containerPermission = resolvedContainerPermission;
    }

    boolean canBuild(Player player, Block block) throws ReflectiveOperationException {
        Object claim = claimAt(block);
        if (claim == null) return true;
        return playerCheckPermission.invoke(claim, player, buildPermission, null) == null;
    }

    boolean canBuild(UUID owner, Block block) throws ReflectiveOperationException {
        Player online = Bukkit.getPlayer(owner);
        if (online != null) return canBuild(online, block);
        return check(owner, block, buildPermission);
    }

    boolean canAccessContainer(UUID owner, Block block) throws ReflectiveOperationException {
        Player online = Bukkit.getPlayer(owner);
        if (online != null) {
            Object claim = claimAt(block);
            return claim == null || playerCheckPermission.invoke(claim, online, containerPermission, null) == null;
        }
        return check(owner, block, containerPermission);
    }

    private boolean check(UUID owner, Block block, Object permission) throws ReflectiveOperationException {
        Object claim = claimAt(block);
        return claim == null || checkPermission.invoke(claim, owner, permission, null) == null;
    }

    private Object claimAt(Block block) throws ReflectiveOperationException {
        return getClaimAt.invoke(dataStore, block.getLocation(), true, null);
    }
}
