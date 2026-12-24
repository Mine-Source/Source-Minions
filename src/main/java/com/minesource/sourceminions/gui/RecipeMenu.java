package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.registry.RecipeManager;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Shows the crafting recipe of a minion type as a 3x3 grid (view only). */
public final class RecipeMenu extends Menu {

    private static final int[][] GRID = {{11, 12, 13}, {20, 21, 22}, {29, 30, 31}};

    private final TypeDef type;
    private final Menu back;

    public RecipeMenu(SourceMinionsPlugin plugin, Player viewer, TypeDef type, Menu back) {
        super(plugin, viewer);
        this.type = type;
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.recipe.title", "type", plugin.lang().typeName(lang, type));
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    protected void build() {
        RecipeManager.View v = plugin.recipes().viewOf(type.id);
        if (v == null) {
            set(22, Items.named(Material.BARRIER, t("gui.recipe.none"), tl("gui.recipe.none-lore")));
        } else {
            for (int row = 0; row < 3; row++) {
                String line = row < v.shape().length ? v.shape()[row] : "";
                for (int col = 0; col < 3; col++) {
                    char ch = col < line.length() ? line.charAt(col) : ' ';
                    Material mat = ch == ' ' ? null : v.ingredients().get(ch);
                    if (mat != null) {
                        set(GRID[row][col], Items.named(mat, "&f" + Text.nice(mat.name())));
                    }
                }
            }
            set(24, plugin.itemFactory().minion(type, 1, null, 0));
        }
        set(4, Items.named(type.icon, t("gui.recipe.header", "type", plugin.lang().typeName(lang, type)),
                tl("gui.recipe.header-lore", "category", t("category." + type.category.name()), "maxtier", String.valueOf(type.maxTier()))));
        if (back != null) {
            backButton(36, back);
        }
        fillEmpty();
    }
}
