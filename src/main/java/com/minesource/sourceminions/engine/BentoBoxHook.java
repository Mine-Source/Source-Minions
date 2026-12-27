package com.minesource.sourceminions.engine;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

/** Reflection-only BentoBox adapter for island rank and world protection flags. */
final class BentoBoxHook {

    private final Object islandsManager;
    private final Object islandWorldManager;
    private final Class<?> userClass;
    private final Class<?> flagClass;
    private final Method getIslandAt;
    private final Method islandUniqueId;
    private final Method inWorld;
    private final Method userByUuid;
    private final Method userByPlayer;
    private final Method islandAllowed;
    private final Method flagWorldSetting;
    private final Object breakBlocks;
    private final Object placeBlocks;
    private final Object container;

    BentoBoxHook() throws ReflectiveOperationException {
        Plugin plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("BentoBox");
        if (plugin == null || !plugin.isEnabled()) {
            throw new IllegalStateException("BentoBox is not enabled");
        }
        ClassLoader loader = plugin.getClass().getClassLoader();
        Class<?> bentoClass = Class.forName("world.bentobox.bentobox.BentoBox", true, loader);
        Object bento = bentoClass.getMethod("getInstance").invoke(null);
        islandsManager = bentoClass.getMethod("getIslands").invoke(bento);
        islandWorldManager = bentoClass.getMethod("getIWM").invoke(bento);

        Class<?> islandClass = Class.forName(
                "world.bentobox.bentobox.database.objects.Island", true, loader);
        userClass = Class.forName("world.bentobox.bentobox.api.user.User", true, loader);
        flagClass = Class.forName("world.bentobox.bentobox.api.flags.Flag", true, loader);
        Class<?> flagsClass = Class.forName("world.bentobox.bentobox.lists.Flags", true, loader);
        Class<?> islandsManagerClass = Class.forName(
                "world.bentobox.bentobox.managers.IslandsManager", true, loader);
        Class<?> iwmClass = Class.forName(
                "world.bentobox.bentobox.managers.IslandWorldManager", true, loader);

        getIslandAt = islandsManagerClass.getMethod("getIslandAt", Location.class);
        islandUniqueId = islandClass.getMethod("getUniqueId");
        inWorld = iwmClass.getMethod("inWorld", World.class);
        userByUuid = userClass.getMethod("getInstance", UUID.class);
        userByPlayer = userClass.getMethod("getInstance", Player.class);
        islandAllowed = islandClass.getMethod("isAllowed", userClass, flagClass);
        flagWorldSetting = flagClass.getMethod("isSetForWorld", World.class);

        breakBlocks = staticField(flagsClass, "BREAK_BLOCKS");
        placeBlocks = staticField(flagsClass, "PLACE_BLOCKS");
        container = staticField(flagsClass, "CONTAINER");
    }

    String islandKeyAt(Location location) throws ReflectiveOperationException {
        if (!Boolean.TRUE.equals(inWorld.invoke(islandWorldManager, location.getWorld()))) return null;
        Optional<?> island = (Optional<?>) getIslandAt.invoke(islandsManager, location);
        if (island.isEmpty()) return null;
        Object id = islandUniqueId.invoke(island.get());
        return id == null ? null : id.toString();
    }

    boolean canBuild(Player player, Block block) throws ReflectiveOperationException {
        Object user = userByPlayer.invoke(null, player);
        return allowed(user, block.getLocation(), breakBlocks)
                && allowed(user, block.getLocation(), placeBlocks);
    }

    boolean canBuild(UUID owner, Block block) throws ReflectiveOperationException {
        Object user = userByUuid.invoke(null, owner);
        return allowed(user, block.getLocation(), breakBlocks)
                && allowed(user, block.getLocation(), placeBlocks);
    }

    boolean canAccessContainer(UUID owner, Block block) throws ReflectiveOperationException {
        Object user = userByUuid.invoke(null, owner);
        return allowed(user, block.getLocation(), container);
    }

    private boolean allowed(Object user, Location location, Object flag)
            throws ReflectiveOperationException {
        Optional<?> island = (Optional<?>) getIslandAt.invoke(islandsManager, location);
        if (island.isPresent()) {
            return Boolean.TRUE.equals(islandAllowed.invoke(island.get(), user, flag));
        }
        // BentoBox worlds can define wilderness protection separately from island rank settings.
        if (!Boolean.TRUE.equals(inWorld.invoke(islandWorldManager, location.getWorld()))) {
            return true;
        }
        return Boolean.TRUE.equals(flagWorldSetting.invoke(flag, location.getWorld()));
    }

    private static Object staticField(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getField(name);
        return field.get(null);
    }
}
