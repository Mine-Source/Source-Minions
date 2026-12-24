package com.minesource.sourceminions.util;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Inventory helpers shared by menus, commands and services. */
public final class Items {

    private Items() {
    }

    public static boolean isEmpty(ItemStack i) {
        return i == null || i.getType().isAir() || i.getAmount() <= 0;
    }

    public static ItemStack named(Material mat, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Text.color(name));
            if (lore != null && !lore.isEmpty()) {
                List<String> l = new ArrayList<>(lore.size());
                for (String s : lore) {
                    l.add(Text.color(s));
                }
                meta.setLore(l);
            }
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
            it.setItemMeta(meta);
        }
        return it;
    }

    public static ItemStack named(Material mat, String name, String... lore) {
        return named(mat, name, List.of(lore));
    }

    /** How many items of this stack the player inventory can still take. */
    public static int roomFor(Player p, ItemStack stack) {
        PlayerInventory inv = p.getInventory();
        int room = 0;
        int max = stack.getMaxStackSize();
        for (ItemStack s : inv.getStorageContents()) {
            if (isEmpty(s)) {
                room += max;
            } else if (s.isSimilar(stack)) {
                room += Math.max(0, max - s.getAmount());
            }
        }
        return room;
    }

    public static boolean hasRoom(Player p, ItemStack stack) {
        return roomFor(p, stack) >= stack.getAmount();
    }

    /**
     * Gives the stack to the player. Anything that does not fit is returned
     * (never dropped silently); callers decide what to do with the remainder.
     */
    public static ItemStack give(Player p, ItemStack stack) {
        if (isEmpty(stack)) {
            return null;
        }
        var left = p.getInventory().addItem(stack.clone());
        if (left.isEmpty()) {
            return null;
        }
        return left.values().iterator().next();
    }

    /** Gives, and drops what does not fit at the player's feet. Used for explicit rewards only. */
    public static void giveOrDrop(Player p, ItemStack stack) {
        ItemStack left = give(p, stack);
        if (left != null) {
            Location l = p.getLocation();
            l.getWorld().dropItem(l, left);
        }
    }

    public static int count(Player p, Material mat) {
        int c = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s != null && s.getType() == mat && !s.hasItemMeta()) {
                c += s.getAmount();
            }
        }
        return c;
    }

    /** Removes plain (meta-less) items of a material. Caller must check count() first. */
    public static boolean take(Player p, Material mat, int amount) {
        if (count(p, mat) < amount) {
            return false;
        }
        int left = amount;
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack s = contents[i];
            if (s == null || s.getType() != mat || s.hasItemMeta()) {
                continue;
            }
            int take = Math.min(left, s.getAmount());
            left -= take;
            if (take >= s.getAmount()) {
                contents[i] = null;
            } else {
                s.setAmount(s.getAmount() - take);
            }
        }
        p.getInventory().setStorageContents(contents);
        return true;
    }

    public static Material material(String name, Material fallback) {
        if (name == null) {
            return fallback;
        }
        Material m = Material.matchMaterial(name.trim());
        return m == null ? fallback : m;
    }
}
