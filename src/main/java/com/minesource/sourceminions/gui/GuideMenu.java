package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** In-game guide: one item per topic, text comes from the language files (guide.* keys). */
public final class GuideMenu extends Menu {

    private static final String[] TOPICS = {"basics", "fuel", "upgrades", "storage", "logistics", "spec", "profiles", "offline", "tiers"};
    private static final Material[] ICONS = {Material.ARMOR_STAND, Material.COAL, Material.ENCHANTED_BOOK, Material.CHEST, Material.HOPPER,
            Material.NETHER_STAR, Material.COMPARATOR, Material.CLOCK, Material.ANVIL};
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 21, 23};

    private final Menu back;

    public GuideMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        super(plugin, viewer);
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.guide.title");
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected void build() {
        for (int i = 0; i < TOPICS.length; i++) {
            set(SLOTS[i], Items.named(ICONS[i], t("guide." + TOPICS[i] + ".name"), tl("guide." + TOPICS[i] + ".text")));
        }
        if (back != null) {
            backButton(27, back);
        }
        fillEmpty();
    }
}
