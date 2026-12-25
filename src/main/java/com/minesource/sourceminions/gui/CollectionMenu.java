package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.engine.ProgressionService;
import com.minesource.sourceminions.model.Category;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Every minion type and the tiers the player has already created. Click to see the recipe. */
public final class CollectionMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final Menu back;
    private Category filter;      // null = all
    private int page;

    public CollectionMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        super(plugin, viewer);
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.collection.title");
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected void build() {
        PlayerData pd = plugin.store().getOrCreate(viewer.getUniqueId(), viewer.getName());
        List<TypeDef> list = new ArrayList<>();
        int totalTiers = 0;
        int foundTiers = 0;
        for (TypeDef t : plugin.types().all()) {
            totalTiers += t.maxTier();
            for (int tier = 1; tier <= t.maxTier(); tier++) {
                if (pd.discovered.contains(ProgressionService.key(t.id, tier))) {
                    foundTiers++;
                }
            }
            if (filter == null || t.category == filter) {
                list.add(t);
            }
        }
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= list.size()) {
                break;
            }
            TypeDef def = list.get(idx);
            StringBuilder tiers = new StringBuilder();
            int found = 0;
            for (int tier = 1; tier <= def.maxTier(); tier++) {
                boolean has = pd.discovered.contains(ProgressionService.key(def.id, tier));
                if (has) {
                    found++;
                }
                tiers.append(has ? "&a" : "&8").append(roman(tier)).append(' ');
            }
            List<String> lore = new ArrayList<>(tl("gui.collection.entry-lore",
                    "category", t("category." + def.category.name()), "found", String.valueOf(found),
                    "max", String.valueOf(def.maxTier()), "tiers", tiers.toString().trim()));
            Material icon = found == 0 ? Material.GRAY_DYE : def.icon;
            String name = (found == 0 ? "&7" : "&f") + plugin.lang().typeName(lang, def);
            set(i, Items.named(icon, name, lore), c -> {
                click();
                new RecipeMenu(plugin, viewer, def, this).open();
            });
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
        set(49, Items.named(Material.HOPPER, t("gui.collection.filter-name", "filter", filter == null ? t("common.all") : t("category." + filter.name())),
                tl("gui.collection.filter-lore")), c -> {
            click();
            Category[] v = Category.values();
            if (filter == null) {
                filter = v[0];
            } else if (filter.ordinal() + 1 < v.length) {
                filter = v[filter.ordinal() + 1];
            } else {
                filter = null;
            }
            page = 0;
            refresh();
        });
        set(48, Items.named(Material.KNOWLEDGE_BOOK, t("gui.collection.summary-name"), tl("gui.collection.summary-lore",
                "found", String.valueOf(foundTiers), "total", String.valueOf(totalTiers),
                "bar", Text.bar(totalTiers == 0 ? 0 : (double) foundTiers / totalTiers, 20, "&a", "&8"),
                "slots", String.valueOf(plugin.progression().discoverySlots(pd)),
                "resource-slots", String.valueOf(plugin.progression().collectionSlots(pd)),
                "produced", Text.num(pd.totalProduced),
                "material-tiers", Text.num(plugin.progression().totalMaterialCollectionTiers(pd)),
                "collection-bonus", String.valueOf(plugin.progression().materialCollectionSlotRewards(pd)),
                "next-milestone", !plugin.settings().collectionEnabled
                        ? t("gui.collection.disabled")
                        : plugin.progression().nextCollectionMilestone(pd) == 0
                        ? t("gui.collection.complete")
                        : Text.num(plugin.progression().nextCollectionMilestone(pd)),
                "next-material-milestone", !plugin.settings().collectionEnabled
                        ? t("gui.collection.disabled")
                        : plugin.progression().nextMaterialCollectionSlotMilestone(pd) == 0
                        ? t("gui.collection.complete")
                        : Text.num(plugin.progression().totalMaterialCollectionTiers(pd)) + " / "
                        + Text.num(plugin.progression().nextMaterialCollectionSlotMilestone(pd)))));
        if (back != null) {
            backButton(46, back);
        }
    }

    static String roman(int n) {
        String[] r = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII", "XIV", "XV"};
        return n >= 1 && n <= r.length ? r[n - 1] : String.valueOf(n);
    }
}
