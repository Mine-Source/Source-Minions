package com.minesource.sourceminions.engine;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reflection-only SuperiorSkyblock2 adapter.
 *
 * Uses the public API's configured block-category requirements instead of assuming
 * privileges named "Break", "Build" or "CHEST_ACCESS" exist. Those names are not
 * built-in SuperiorSkyblock privileges and caused the entire hook to fail closed.
 */
final class SuperiorSkyblockHook {

    private final Method getIslandAt;
    private final Method islandUniqueId;
    private final Method getPlayer;
    private final Method hasPermission;
    private final Method hasSettingsEnabled;
    private final Method getCategories;
    private final Method getRequiredPrivilege;
    private final Method getRequiredFlag;
    private final Method keyOfMaterial;
    private final Object allBlockCategory;
    private final Object breakAction;
    private final Object placeAction;
    private final Object interactAction;

    SuperiorSkyblockHook() throws ReflectiveOperationException {
        Plugin plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2");
        if (plugin == null || !plugin.isEnabled()) {
            throw new IllegalStateException("SuperiorSkyblock2 is not enabled");
        }
        ClassLoader loader = plugin.getClass().getClassLoader();

        Class<?> api = Class.forName("com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI", true, loader);
        Class<?> islandClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.Island", true, loader);
        Class<?> playerClass = Class.forName("com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer", true, loader);
        Class<?> settingsClass = Class.forName("com.bgsoftware.superiorskyblock.api.config.SettingsManager", true, loader);
        Class<?> mapperClass = Class.forName(
                "com.bgsoftware.superiorskyblock.api.config.SettingsManager$CategoriesMapper", true, loader);
        Class<?> categoryClass = Class.forName("com.bgsoftware.superiorskyblock.api.key.KeyCategory", true, loader);
        Class<?> actionClass = Class.forName("com.bgsoftware.superiorskyblock.api.key.KeyCategory$Action", true, loader);
        Class<?> keyClass = Class.forName("com.bgsoftware.superiorskyblock.api.key.Key", true, loader);
        Class<?> privilegeClass = Class.forName(
                "com.bgsoftware.superiorskyblock.api.island.IslandPrivilege", true, loader);
        Class<?> flagClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.IslandFlag", true, loader);

        getIslandAt = api.getMethod("getIslandAt", Location.class);
        getPlayer = api.getMethod("getPlayer", UUID.class);
        Object settings = api.getMethod("getSettings").invoke(null);
        Object mapper = settingsClass.getMethod("getBlockCategoriesMapping").invoke(settings);
        getCategories = mapperClass.getMethod("getCategories", keyClass);
        allBlockCategory = mapperClass.getMethod("getCategoryByName", String.class).invoke(mapper, "ALL");
        if (allBlockCategory == null) {
            throw new NoSuchMethodException("SuperiorSkyblock block category ALL is unavailable");
        }

        islandUniqueId = islandClass.getMethod("getUniqueId");
        hasPermission = islandClass.getMethod("hasPermission", playerClass, privilegeClass);
        hasSettingsEnabled = islandClass.getMethod("hasSettingsEnabled", flagClass);
        getRequiredPrivilege = categoryClass.getMethod("getRequiredPrivilege", actionClass);
        getRequiredFlag = categoryClass.getMethod("getRequiredFlag", actionClass);
        keyOfMaterial = keyClass.getMethod("of", Material.class);

        @SuppressWarnings({"rawtypes", "unchecked"})
        Object breakValue = Enum.valueOf((Class) actionClass, "BREAK");
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object placeValue = Enum.valueOf((Class) actionClass, "PLACE");
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object interactValue = Enum.valueOf((Class) actionClass, "INTERACT");
        breakAction = breakValue;
        placeAction = placeValue;
        interactAction = interactValue;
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
        return player != null && allowed(island, player, List.of(allBlockCategory), placeAction);
    }

    boolean canWork(UUID owner, Block block, Material workMaterial) throws ReflectiveOperationException {
        Object island = getIslandAt.invoke(null, block.getLocation());
        if (island == null) return true;
        Object player = getPlayer.invoke(null, owner);
        if (player == null) return false;
        List<?> categories = categoriesFor(workMaterial == null ? block.getType() : workMaterial);
        return allowed(island, player, categories, breakAction)
                && allowed(island, player, categories, placeAction);
    }

    boolean canAccessContainer(UUID owner, Block block) throws ReflectiveOperationException {
        Object island = getIslandAt.invoke(null, block.getLocation());
        if (island == null) return true;
        Object player = getPlayer.invoke(null, owner);
        return player != null && allowed(island, player, categoriesFor(block.getType()), interactAction);
    }

    private List<?> categoriesFor(Material material) throws ReflectiveOperationException {
        Object key = keyOfMaterial.invoke(null, material);
        Object result = getCategories.invoke(
                Class.forName("com.bgsoftware.superiorskyblock.api.config.SettingsManager", true,
                        material.getClass().getClassLoader()).cast(null), key);
        return result == null ? List.of(allBlockCategory) : (List<?>) result;
    }

    private boolean allowed(Object island, Object player, List<?> categories, Object action)
            throws ReflectiveOperationException {
        List<Object> checked = new ArrayList<>(categories);
        if (!checked.contains(allBlockCategory)) checked.add(allBlockCategory);
        for (Object category : checked) {
            Object privilege = getRequiredPrivilege.invoke(category, action);
            if (privilege != null && !Boolean.TRUE.equals(hasPermission.invoke(island, player, privilege))) {
                return false;
            }
            Object flag = getRequiredFlag.invoke(category, action);
            if (flag != null && !Boolean.TRUE.equals(hasSettingsEnabled.invoke(island, flag))) {
                return false;
            }
        }
        return true;
    }
}
