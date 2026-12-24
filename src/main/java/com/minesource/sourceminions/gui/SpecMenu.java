package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.manager.MinionOps.Result;
import com.minesource.sourceminions.model.Cost;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.SpecDef;
import com.minesource.sourceminions.model.Specialization;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Choose the specialization of a minion: every option is a trade-off, switching has a cooldown and a price. */
public final class SpecMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14};
    private final UUID minionId;
    private final Menu back;

    public SpecMenu(SourceMinionsPlugin plugin, Player viewer, Minion m, Menu back) {
        super(plugin, viewer);
        this.minionId = m.id;
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.spec.title");
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        Minion m = plugin.minions().get(minionId);
        if (m == null || !m.placed) {
            viewer.closeInventory();
            return;
        }
        Specialization[] opts = {Specialization.SPEED, Specialization.PRODUCTION, Specialization.EFFICIENCY,
                Specialization.STORAGE, Specialization.SPECIAL};
        for (int i = 0; i < opts.length; i++) {
            Specialization sp = opts[i];
            SpecDef def = plugin.settings().specs.get(sp);
            if (def == null) {
                continue;
            }
            List<String> lore = new ArrayList<>(tl("gui.spec.option-lore", "desc", t("spec." + sp.name() + "-desc"),
                    "tier", String.valueOf(def.minTier()), "cooldown", Text.duration(def.cooldownMs())));
            lore.addAll(plugin.itemFactory().effectLines(lang, def.effects()));
            for (Cost c : def.cost()) {
                int have = Items.count(viewer, c.material());
                lore.add(t("gui.spec.cost-line", "item", Text.nice(c.material().name()), "amount", String.valueOf(c.amount()),
                        "color", have >= c.amount() ? "&a" : "&c"));
            }
            boolean current = m.spec == sp;
            lore.add(current ? t("gui.spec.current") : t("gui.spec.click"));
            Material icon = switch (sp) {
                case SPEED -> Material.SUGAR;
                case PRODUCTION -> Material.GOLD_INGOT;
                case EFFICIENCY -> Material.REDSTONE;
                case STORAGE -> Material.CHEST;
                default -> Material.AMETHYST_SHARD;
            };
            var item = Items.named(icon, t("spec." + sp.name()), lore);
            if (current) {
                var meta = item.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                item.setItemMeta(meta);
            }
            set(SLOTS[i], item, c -> {
                click();
                Result r = plugin.ops().setSpecialization(viewer, m, sp);
                msg(r == Result.OK ? "gui.spec.done" : "ops." + r.name());
                refresh();
            });
        }
        set(16, Items.named(Material.BARRIER, t("spec.NONE"), tl("gui.spec.none-lore")), c -> {
            click();
            Result r = plugin.ops().setSpecialization(viewer, m, Specialization.NONE);
            msg(r == Result.OK ? "gui.spec.done" : "ops." + r.name());
            refresh();
        });
        if (back != null) {
            backButton(22, back);
        }
        fillEmpty();
    }
}
