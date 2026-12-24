package com.minesource.sourceminions.model;

import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Slot based item container backing minion storage and the player depot.
 * All mutation happens on the main thread through transactional methods
 * (add returns what did not fit, take removes exactly what it returns), so
 * items can neither be duplicated nor lost.
 */
public final class Vault {

    private ItemStack[] slots;

    public Vault(int size) {
        this.slots = new ItemStack[Math.max(0, size)];
    }

    public int size() {
        return slots.length;
    }

    public ItemStack get(int i) {
        return i < 0 || i >= slots.length ? null : slots[i];
    }

    public void set(int i, ItemStack s) {
        if (i >= 0 && i < slots.length) {
            slots[i] = Items.isEmpty(s) ? null : s;
        }
    }

    public int used() {
        int c = 0;
        for (ItemStack s : slots) {
            if (!Items.isEmpty(s)) {
                c++;
            }
        }
        return c;
    }

    public boolean isEmpty() {
        return used() == 0;
    }

    /** Highest used slot index + 1 (items beyond a smaller size would be lost). */
    public int usedExtent() {
        for (int i = slots.length - 1; i >= 0; i--) {
            if (!Items.isEmpty(slots[i])) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Resizes. Shrinking is refused (returns false) if it would drop items; items are compacted first. */
    public boolean resize(int newSize) {
        newSize = Math.max(0, newSize);
        if (newSize == slots.length) {
            return true;
        }
        if (newSize < slots.length) {
            if (used() > newSize) {
                return false;
            }
            compact();
        }
        ItemStack[] n = new ItemStack[newSize];
        System.arraycopy(slots, 0, n, 0, Math.min(slots.length, newSize));
        slots = n;
        return true;
    }

    public boolean canResize(int newSize) {
        return newSize >= slots.length || used() <= newSize;
    }

    /** Moves all items to the lowest slots, keeping order. */
    public void compact() {
        int w = 0;
        for (int r = 0; r < slots.length; r++) {
            if (!Items.isEmpty(slots[r])) {
                if (r != w) {
                    slots[w] = slots[r];
                    slots[r] = null;
                }
                w++;
            }
        }
    }

    /** Adds a stack, returns the part that did not fit (null if everything fit). */
    public ItemStack add(ItemStack in) {
        if (Items.isEmpty(in)) {
            return null;
        }
        ItemStack rest = in.clone();
        int max = rest.getMaxStackSize();
        for (int i = 0; i < slots.length && rest.getAmount() > 0; i++) {
            ItemStack s = slots[i];
            if (!Items.isEmpty(s) && s.getAmount() < max && s.isSimilar(rest)) {
                int mv = Math.min(max - s.getAmount(), rest.getAmount());
                s.setAmount(s.getAmount() + mv);
                rest.setAmount(rest.getAmount() - mv);
            }
        }
        for (int i = 0; i < slots.length && rest.getAmount() > 0; i++) {
            if (Items.isEmpty(slots[i])) {
                int mv = Math.min(max, rest.getAmount());
                ItemStack put = rest.clone();
                put.setAmount(mv);
                slots[i] = put;
                rest.setAmount(rest.getAmount() - mv);
            }
        }
        return rest.getAmount() > 0 ? rest : null;
    }

    /** Adds a plain material (any amount, long safe). Returns the amount that did not fit. */
    public long addMaterial(Material mat, long amount) {
        if (amount <= 0) {
            return 0;
        }
        int max = mat.getMaxStackSize();
        long left = amount;
        for (int i = 0; i < slots.length && left > 0; i++) {
            ItemStack s = slots[i];
            if (!Items.isEmpty(s) && s.getType() == mat && !s.hasItemMeta() && s.getAmount() < max) {
                int mv = (int) Math.min(max - s.getAmount(), left);
                s.setAmount(s.getAmount() + mv);
                left -= mv;
            }
        }
        for (int i = 0; i < slots.length && left > 0; i++) {
            if (Items.isEmpty(slots[i])) {
                int mv = (int) Math.min(max, left);
                slots[i] = new ItemStack(mat, mv);
                left -= mv;
            }
        }
        return left;
    }

    /** True if at least one more item of this plain material fits. */
    public boolean canAccept(Material mat) {
        int max = mat.getMaxStackSize();
        for (ItemStack s : slots) {
            if (Items.isEmpty(s)) {
                return true;
            }
            if (s.getType() == mat && !s.hasItemMeta() && s.getAmount() < max) {
                return true;
            }
        }
        return false;
    }

    /** How many more plain items of this material fit right now. */
    public long roomFor(Material mat) {
        int max = mat.getMaxStackSize();
        long room = 0;
        for (ItemStack s : slots) {
            if (Items.isEmpty(s)) {
                room += max;
            } else if (s.getType() == mat && !s.hasItemMeta()) {
                room += Math.max(0, max - s.getAmount());
            }
        }
        return room;
    }

    public long count(Material mat) {
        long c = 0;
        for (ItemStack s : slots) {
            if (!Items.isEmpty(s) && s.getType() == mat && !s.hasItemMeta()) {
                c += s.getAmount();
            }
        }
        return c;
    }

    /** Removes exactly amount plain items, or nothing. */
    public boolean remove(Material mat, long amount) {
        if (count(mat) < amount) {
            return false;
        }
        long left = amount;
        for (int i = slots.length - 1; i >= 0 && left > 0; i--) {
            ItemStack s = slots[i];
            if (!Items.isEmpty(s) && s.getType() == mat && !s.hasItemMeta()) {
                int mv = (int) Math.min(s.getAmount(), left);
                left -= mv;
                if (mv >= s.getAmount()) {
                    slots[i] = null;
                } else {
                    s.setAmount(s.getAmount() - mv);
                }
            }
        }
        return true;
    }

    /** Removes and returns the stack in slot i (null if empty). */
    public ItemStack take(int i) {
        if (i < 0 || i >= slots.length || Items.isEmpty(slots[i])) {
            return null;
        }
        ItemStack s = slots[i];
        slots[i] = null;
        return s;
    }

    /** Approximate free capacity measured in items. */
    public long freeCapacityItems() {
        long free = 0;
        for (ItemStack s : slots) {
            if (Items.isEmpty(s)) {
                free += 64;
            } else {
                free += Math.max(0, s.getMaxStackSize() - s.getAmount());
            }
        }
        return free;
    }

    public long totalItems() {
        long c = 0;
        for (ItemStack s : slots) {
            if (!Items.isEmpty(s)) {
                c += s.getAmount();
            }
        }
        return c;
    }

    public double fillRatio() {
        return slots.length == 0 ? 1.0 : (double) used() / slots.length;
    }

    /** Defensive copy of the non-empty stacks. */
    public List<ItemStack> snapshot() {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : slots) {
            if (!Items.isEmpty(s)) {
                out.add(s.clone());
            }
        }
        return out;
    }

    /** Raw slot copy for persistence (keeps positions). */
    public ItemStack[] rawCopy() {
        ItemStack[] c = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            c[i] = slots[i] == null ? null : slots[i].clone();
        }
        return c;
    }
}
