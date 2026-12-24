package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Entry point of the GUI (/minions). */
public final class MainMenu extends Menu {

    public MainMenu(SourceMinionsPlugin plugin, Player viewer) {
        super(plugin, viewer);
    }

    @Override
    protected String title() {
        return t("gui.main.title");
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    public boolean live() {
        return true;
    }

    @Override
    protected void build() {
        PlayerData pd = plugin.store().getOrCreate(viewer.getUniqueId(), viewer.getName());
        Settings s = plugin.settings();
        int limit = plugin.progression().slotLimit(pd, viewer);
        int disc = pd.discovered.size();
        int discSlots = plugin.progression().discoverySlots(pd);
        String next = discSlots >= s.discoverySlotCap
                ? t("gui.main.slots-max")
                : t("gui.main.slots-next", "n", String.valueOf(((disc / s.discoveriesPerSlot) + 1) * s.discoveriesPerSlot - disc));

        set(4, Items.named(Material.NETHER_STAR, t("gui.main.slots-name"), tl("gui.main.slots-lore",
                "placed", String.valueOf(pd.placedCount()), "limit", String.valueOf(limit), "total", String.valueOf(pd.minions.size()),
                "disc", String.valueOf(disc), "next", next, "cap", String.valueOf(s.maxSlots))));

        button(19, Material.ARMOR_STAND, "list", "sourceminions.list", () -> new MinionListMenu(plugin, viewer, this).open());
        button(20, Material.KNOWLEDGE_BOOK, "collection", "sourceminions.collection", () -> new CollectionMenu(plugin, viewer, this).open());
        button(21, Material.CHEST, "production", "sourceminions.stats", () -> new ProductionMenu(plugin, viewer, this).open());
        button(22, Material.WRITTEN_BOOK, "stats", "sourceminions.stats", () -> new GlobalStatsMenu(plugin, viewer, this).open());
        button(23, Material.ENDER_CHEST, "depot", "sourceminions.use", () -> new StorageMenu(plugin, viewer, pd, this).open());
        button(24, Material.COMPARATOR, "settings", "sourceminions.use", () -> new SettingsMenu(plugin, viewer, this).open());
        button(25, Material.BOOK, "guide", "sourceminions.use", () -> new GuideMenu(plugin, viewer, this).open());

        set(40, Items.named(Material.BARRIER, t("gui.close"), tl("gui.close-lore")), c -> viewer.closeInventory());
        fillEmpty();
    }

    private void button(int slot, Material icon, String key, String permission, Runnable open) {
        set(slot, Items.named(icon, t("gui.main." + key), tl("gui.main." + key + "-lore")), c -> {
            if (!viewer.hasPermission(permission)) {
                msg("cmd.no-permission");
                return;
            }
            click();
            open.run();
        });
    }
}
