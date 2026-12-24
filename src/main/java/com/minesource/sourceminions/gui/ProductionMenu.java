package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Everything the player's minions have produced, by material, plus the current estimated rate. */
public final class ProductionMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final Menu back;
    private int page;

    public ProductionMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        super(plugin, viewer);
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.production.title");
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected void build() {
        PlayerData pd = plugin.store().getOrCreate(viewer.getUniqueId(), viewer.getName());
        List<Map.Entry<Material, Long>> list = new ArrayList<>(pd.produced.entrySet());
        list.sort(Map.Entry.<Material, Long>comparingByValue(Comparator.reverseOrder()));
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= list.size()) {
                break;
            }
            var e = list.get(idx);
            set(i, Items.named(e.getKey(), "&f" + Text.nice(e.getKey().name()), tl("gui.production.entry-lore",
                    "amount", Text.num(e.getValue()),
                    "stacks", Text.num(e.getValue() / Math.max(1, e.getKey().getMaxStackSize())))));
        }
        for (int i = PER_PAGE; i < 54; i++) {
            set(i, MenuUtil.filler());
        }
        if (page > 0) {
            set(45, Items.named(Material.ARROW, t("gui.prev"), tl("gui.page-lore", "page", String.valueOf(page), "pages", String.valueOf(pages))), c -> {
                page--;
                refresh();
            });
        }
        if (page < pages - 1) {
            set(53, Items.named(Material.ARROW, t("gui.next"), tl("gui.page-lore", "page", String.valueOf(page + 2), "pages", String.valueOf(pages))), c -> {
                page++;
                refresh();
            });
        }
        double perHour = 0;
        int working = 0;
        for (Minion m : pd.minions.values()) {
            TypeDef t = m.placed ? plugin.types().get(m.typeId) : null;
            if (t != null && m.status == MinionStatus.WORKING) {
                working++;
                perHour += plugin.bonuses().itemsPerHour(m, t, plugin.bonuses().current(m));
            }
        }
        set(49, Items.named(Material.CLOCK, t("gui.production.summary-name"), tl("gui.production.summary-lore",
                "total", Text.num(pd.totalProduced), "kinds", String.valueOf(pd.produced.size()),
                "rate", Text.num((long) perHour), "working", String.valueOf(working))));
        if (back != null) {
            backButton(46, back);
        }
    }
}
