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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Panel with the aggregated numbers of all the player's minions (and server load for admins). */
public final class GlobalStatsMenu extends Menu {

    private final Menu back;

    public GlobalStatsMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        super(plugin, viewer);
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.global.title");
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    public boolean live() {
        return true;
    }

    @Override
    protected void build() {
        PlayerData pd = plugin.store().getOrCreate(viewer.getUniqueId(), viewer.getName());
        Map<MinionStatus, Integer> byStatus = new EnumMap<>(MinionStatus.class);
        long actions = 0, worked = 0, idle = 0, fuel = 0, produced = 0, offline = 0;
        double perHour = 0;
        List<Minion> placed = new ArrayList<>();
        for (Minion m : pd.minions.values()) {
            byStatus.merge(m.status, 1, Integer::sum);
            actions += m.stats.actions;
            worked += m.stats.workedMs;
            idle += m.stats.idleMs;
            fuel += m.stats.fuelConsumedMs;
            produced += m.stats.totalProduced;
            offline += m.stats.offlineProduced;
            if (m.placed) {
                placed.add(m);
                TypeDef t = plugin.types().get(m.typeId);
                if (t != null && m.status == MinionStatus.WORKING) {
                    perHour += plugin.bonuses().itemsPerHour(m, t, plugin.bonuses().current(m));
                }
            }
        }
        double eff = worked + idle <= 0 ? 1.0 : (double) worked / (worked + idle);

        set(10, Items.named(Material.ARMOR_STAND, t("gui.global.minions-name"), tl("gui.global.minions-lore",
                "placed", String.valueOf(pd.placedCount()), "limit", String.valueOf(plugin.progression().slotLimit(pd, viewer)),
                "total", String.valueOf(pd.minions.size()))));
        set(11, Items.named(Material.CHEST, t("gui.global.prod-name"), tl("gui.global.prod-lore",
                "total", Text.num(pd.totalProduced), "minions", Text.num(produced), "offline", Text.num(offline),
                "rate", Text.num((long) perHour))));
        set(12, Items.named(Material.CLOCK, t("gui.global.work-name"), tl("gui.global.work-lore",
                "actions", Text.num(actions), "worked", Text.duration(worked), "eff", Text.pct(eff))));
        set(13, Items.named(Material.COAL, t("gui.global.fuel-name"), tl("gui.global.fuel-lore", "consumed", Text.duration(fuel))));

        List<String> st = new ArrayList<>();
        for (MinionStatus s : MinionStatus.values()) {
            int n = byStatus.getOrDefault(s, 0);
            if (n > 0) {
                st.add("&7" + t("status." + s.name()) + ": &f" + n);
            }
        }
        if (st.isEmpty()) {
            st.add("&7" + t("common.none"));
        }
        set(14, Items.named(Material.COMPARATOR, t("gui.global.status-name"), st));

        List<String> top = new ArrayList<>();
        placed.stream().sorted(Comparator.comparingLong((Minion m) -> -m.stats.totalProduced)).limit(5).forEach(m -> {
            TypeDef t = plugin.types().get(m.typeId);
            top.add("&7" + (t == null ? m.typeId : plugin.lang().typeName(lang, t)) + " T" + m.tier + ": &f" + Text.num(m.stats.totalProduced));
        });
        if (top.isEmpty()) {
            top.add("&7" + t("common.none"));
        }
        set(15, Items.named(Material.DIAMOND, t("gui.global.top-name"), top));

        if (viewer.hasPermission("sourceminions.admin")) {
            var perf = plugin.perf();
            set(16, Items.named(Material.REDSTONE_TORCH, t("gui.global.perf-name"), tl("gui.global.perf-lore",
                    "factor", Text.pct(perf.factor()), "tps", Text.dec(perf.tps()), "avg", Text.dec(perf.avgMs()),
                    "max", Text.dec(perf.maxMs()), "queue", String.valueOf(plugin.scheduler().queueSize()),
                    "backlog", String.valueOf(perf.backlog()), "minions", String.valueOf(plugin.minions().placedTotal()))));
        }
        if (back != null) {
            backButton(27, back);
        }
        fillEmpty();
    }
}
