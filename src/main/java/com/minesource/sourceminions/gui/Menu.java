package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Base of every menu. The inventory is a pure VIEW: every click is cancelled by MenuManager before it
 * reaches this class, and items only move through explicit, transactional operations (MinionOps).
 * That is what makes shift-click, double click, drag, number keys and closing at any moment harmless.
 */
public abstract class Menu implements InventoryHolder {

    /** A click on a button. */
    public record Click(Player player, ClickType type, int slot, ItemStack cursor) {
        public boolean left() {
            return type == ClickType.LEFT || type == ClickType.SHIFT_LEFT || type == ClickType.DOUBLE_CLICK;
        }

        public boolean right() {
            return type == ClickType.RIGHT || type == ClickType.SHIFT_RIGHT;
        }

        public boolean shift() {
            return type.isShiftClick();
        }
    }

    protected final SourceMinionsPlugin plugin;
    protected final Player viewer;
    protected String lang;
    protected Inventory inv;
    private final Map<Integer, Consumer<Click>> actions = new HashMap<>();

    protected Menu(SourceMinionsPlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.lang = plugin.lang().langOf(viewer);
    }

    protected abstract String title();

    protected abstract int rows();

    /** Fill the inventory with set(...) calls. Called on open and on every refresh. */
    protected abstract void build();

    /** True if the menu shows time-dependent data and should be refreshed periodically. */
    public boolean live() {
        return false;
    }

    public Player viewer() {
        return viewer;
    }

    public final void open() {
        this.lang = plugin.lang().langOf(viewer);
        this.inv = Bukkit.createInventory(this, rows() * 9, title());
        render();
        viewer.openInventory(inv);
        plugin.menus().opened(viewer, this);
    }

    public final void refresh() {
        if (inv != null) {
            this.lang = plugin.lang().langOf(viewer);
            render();
        }
    }

    private void render() {
        actions.clear();
        inv.clear();
        try {
            build();
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Menu " + getClass().getSimpleName() + " failed to render: " + ex);
            if (plugin.settings().debug) {
                ex.printStackTrace();
            }
            viewer.closeInventory();
        }
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    // ------------------------------------------------------------ building blocks
    protected void set(int slot, ItemStack item, Consumer<Click> action) {
        if (slot < 0 || slot >= inv.getSize()) {
            return;
        }
        inv.setItem(slot, item);
        if (action != null) {
            actions.put(slot, action);
        } else {
            actions.remove(slot);
        }
    }

    protected void set(int slot, ItemStack item) {
        set(slot, item, null);
    }

    protected void fillEmpty() {
        ItemStack pane = Items.named(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) {
                inv.setItem(i, pane);
            }
        }
    }

    protected String t(String key, String... kv) {
        return plugin.lang().tr(lang, key, kv);
    }

    protected List<String> tl(String key, String... kv) {
        return plugin.lang().list(lang, key, kv);
    }

    protected void msg(String key, String... kv) {
        plugin.lang().send(viewer, key, kv);
    }

    /** Soft click sound (string based sound id, safe across API versions). */
    protected void click() {
        if (plugin.settings().sounds) {
            viewer.playSound(viewer.getLocation(), "ui.button.click", 0.4f, 1.2f);
        }
    }

    /** Back/close button helpers shared by menus. */
    protected void backButton(int slot, Menu target) {
        set(slot, Items.named(Material.ARROW, t("gui.back"), tl("gui.back-lore")), c -> {
            click();
            target.open();
        });
    }

    // ------------------------------------------------------------------- events
    final void handleClick(InventoryClickEvent e) {
        Consumer<Click> a = actions.get(e.getSlot());
        if (a == null) {
            return;
        }
        try {
            a.accept(new Click(viewer, e.getClick(), e.getSlot(), e.getCursor()));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Menu click failed in " + getClass().getSimpleName() + ": " + ex);
            if (plugin.settings().debug) {
                ex.printStackTrace();
            }
        }
    }

    /** Shift-click on the player's own inventory while this menu is open. Default: ignored. */
    protected void onBottomShiftClick(ItemStack clicked, int slot) {
    }

    final void handleBottomShift(InventoryClickEvent e) {
        ItemStack it = e.getCurrentItem();
        if (!Items.isEmpty(it)) {
            try {
                onBottomShiftClick(it, e.getSlot());
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Shift-click failed in " + getClass().getSimpleName() + ": " + ex);
            }
        }
    }

    public void onClose() {
    }
}
