package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Reflection-only Lands adapter. No Lands API classes are loaded unless the integration is enabled. */
final class LandsHook {
    private final Object integration;
    private final Method getWorld;
    private final Method getLandPlayer;
    private final Method hasRoleFlag;
    private final Method hasRoleFlagByUuid;
    private final Object blockBreak;
    private final Object blockPlace;
    private final Object interactContainer;

    LandsHook(SourceMinionsPlugin plugin) throws ReflectiveOperationException {
        Plugin lands = org.bukkit.Bukkit.getPluginManager().getPlugin("Lands");
        if (lands == null || !lands.isEnabled()) throw new IllegalStateException("Lands is not enabled");
        ClassLoader loader = lands.getClass().getClassLoader();
        Class<?> integrationClass = Class.forName("me.angeschossen.lands.api.LandsIntegration", true, loader);
        Class<?> landWorldClass = Class.forName("me.angeschossen.lands.api.land.LandWorld", true, loader);
        Class<?> landPlayerClass = Class.forName("me.angeschossen.lands.api.player.LandPlayer", true, loader);
        Class<?> flagsClass = Class.forName("me.angeschossen.lands.api.flags.type.Flags", true, loader);
        Class<?> roleFlagClass = Class.forName("me.angeschossen.lands.api.flags.type.RoleFlag", true, loader);
        integration = integrationClass.getMethod("of", Plugin.class).invoke(null, plugin);
        getWorld = integrationClass.getMethod("getWorld", World.class);
        getLandPlayer = integrationClass.getMethod("getLandPlayer", UUID.class);
        hasRoleFlag = landWorldClass.getMethod("hasRoleFlag", landPlayerClass, Location.class,
                roleFlagClass, Material.class, boolean.class);
        // Newer Lands APIs expose a UUID overload for owners who are not currently online.
        // Keep it optional so older supported Lands versions continue working for online owners.
        Method uuidFlagCheck;
        try {
            uuidFlagCheck = landWorldClass.getMethod("hasRoleFlag", UUID.class, Location.class, roleFlagClass);
        } catch (NoSuchMethodException olderApi) {
            uuidFlagCheck = null;
        }
        hasRoleFlagByUuid = uuidFlagCheck;
        blockBreak = flagsClass.getField("BLOCK_BREAK").get(null);
        blockPlace = flagsClass.getField("BLOCK_PLACE").get(null);
        interactContainer = flagsClass.getField("INTERACT_CONTAINER").get(null);
    }

    boolean canPlace(UUID owner, Block block) throws ReflectiveOperationException {
        return allowed(owner, block, blockPlace, block.getType());
    }

    boolean canWork(UUID owner, Block block, Material workMaterial) throws ReflectiveOperationException {
        Material material = workMaterial == null ? block.getType() : workMaterial;
        return allowed(owner, block, blockBreak, material) && allowed(owner, block, blockPlace, material);
    }

    boolean canAccessContainer(UUID owner, Block block) throws ReflectiveOperationException {
        return allowed(owner, block, interactContainer, block.getType());
    }

    private boolean allowed(UUID owner, Block block, Object flag, Material material) throws ReflectiveOperationException {
        Object world = getWorld.invoke(integration, block.getWorld());
        if (world == null) return true;
        Object player = getLandPlayer.invoke(integration, owner);
        if (player != null) {
            return Boolean.TRUE.equals(hasRoleFlag.invoke(
                    world, player, block.getLocation(), flag, material, false));
        }
        // Do not reject all minion work just because Lands has no loaded LandPlayer for
        // a disconnected owner. The UUID overload checks the owner's configured role flag.
        return hasRoleFlagByUuid != null
                && Boolean.TRUE.equals(hasRoleFlagByUuid.invoke(world, owner, block.getLocation(), flag));
    }
}