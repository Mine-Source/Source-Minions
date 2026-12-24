package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.manager.MinionOps.Result;
import com.minesource.sourceminions.model.AutomationProfile;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.ProfileDef;
import com.minesource.sourceminions.model.ResourceDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Automation profile selection plus, for the selective profile, the list of resources to produce. */
public final class ProfileMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14};
    private final UUID minionId;
    private final Menu back;

    public ProfileMenu(SourceMinionsPlugin plugin, Player viewer, Minion m, Menu back) {
        super(plugin, viewer);
        this.minionId = m.id;
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.profile.title");
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected void build() {
        Minion m = plugin.minions().get(minionId);
        TypeDef type = m == null ? null : plugin.types().get(m.typeId);
        if (m == null || type == null || !m.placed) {
            viewer.closeInventory();
            return;
        }
        AutomationProfile[] all = AutomationProfile.values();
        for (int i = 0; i < all.length; i++) {
            AutomationProfile p = all[i];
            ProfileDef def = plugin.settings().profiles.get(p);
            List<String> lore = new ArrayList<>(tl("gui.profile.option-lore", "desc", t("profile." + p.name() + "-desc"),
                    "speed", Text.signedPct(def.speed() - 1.0), "fuel", Text.signedPct(def.fuelUse() - 1.0),
                    "output", Text.signedPct(def.outputChance()), "threshold", String.valueOf(def.depositThreshold())));
            boolean current = m.profile == p;
            lore.add(current ? t("gui.profile.current") : t("gui.profile.click"));
            var item = Items.named(profileIcon(p), t("profile." + p.name()), lore);
            if (current) {
                var meta = item.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                item.setItemMeta(meta);
            }
            set(SLOTS[i], item, c -> {
                click();
                Result r = plugin.ops().setProfile(viewer, m, p);
                msg(r == Result.OK ? "gui.profile.done" : "ops." + r.name());
                refresh();
            });
        }
        if (plugin.settings().profiles.get(m.profile).selective()) {
            buildSelective(m, type);
        }
        if (back != null) {
            backButton(31, back);
        }
        fillEmpty();
    }

    private Material profileIcon(AutomationProfile p) {
        return switch (p) {
            case BALANCED -> Material.COMPASS;
            case MAX_PRODUCTION -> Material.BLAZE_POWDER;
            case FUEL_SAVER -> Material.COAL;
            case STORAGE_PRIORITY -> Material.ENDER_CHEST;
            case SELECTIVE -> Material.SPYGLASS;
        };
    }

    private void buildSelective(Minion m, TypeDef type) {
        set(18, Items.named(Material.WRITABLE_BOOK, t("gui.profile.selective-name"), tl("gui.profile.selective-lore")));
        int slot = 19;
        for (ResourceDef r : type.resources) {
            if (slot > 26) {
                break;
            }
            boolean on = m.selective.contains(r.item());
            ItemStack it = Items.named(r.item(), (on ? "&a" : "&7") + Text.nice(r.item().name()),
                    tl(on ? "gui.profile.selected" : "gui.profile.not-selected"));
            if (on) {
                var meta = it.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                it.setItemMeta(meta);
            }
            set(slot++, it, c -> {
                click();
                if (!plugin.minions().can(viewer, m, Access.UPGRADE)) {
                    msg("ops.NO_ACCESS");
                    return;
                }
                if (!m.selective.remove(r.item())) {
                    m.selective.add(r.item());
                }
                m.invalidate();
                plugin.store().markDirty(m.owner);
                refresh();
            });
        }
    }
}
