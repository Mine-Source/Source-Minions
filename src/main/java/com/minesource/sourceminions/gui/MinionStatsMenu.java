package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStats;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Detailed diagnostics of one minion: counters, rates, active modifiers, top resources and history. */
public final class MinionStatsMenu extends Menu {

    private final UUID minionId;
    private final Menu back;

    public MinionStatsMenu(SourceMinionsPlugin plugin, Player viewer, Minion m, Menu back) {
        super(plugin, viewer);
        this.minionId = m.id;
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.stats.title");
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
        Minion m = plugin.minions().get(minionId);
        TypeDef t = m == null ? null : plugin.types().get(m.typeId);
        if (m == null || t == null || !m.placed || !plugin.minions().can(viewer, m, Access.VIEW)) {
            viewer.closeInventory();
            return;
        }
        Bonuses b = plugin.bonuses().current(m);
        MinionStats s = m.stats;
        double perHour = plugin.bonuses().itemsPerHour(m, t, b);
        long free = m.vault.freeCapacityItems();
        String eta = perHour <= 0 ? "-" : (free <= 0 ? t("gui.storage.full") : Text.duration((long) (free / perHour * 3_600_000.0)));

        set(10, Items.named(Material.CLOCK, t("gui.stats.work-name"), tl("gui.stats.work-lore",
                "actions", Text.num(s.actions), "worked", Text.duration(s.workedMs), "idle", Text.duration(s.idleMs),
                "eff", Text.pct(s.efficiency()))));
        set(11, Items.named(Material.CHEST, t("gui.stats.prod-name"), tl("gui.stats.prod-lore",
                "total", Text.num(s.totalProduced), "offline", Text.num(s.offlineProduced),
                "rate", Text.num((long) perHour), "eta", eta)));
        set(12, Items.named(Material.COAL, t("gui.stats.fuel-name"), tl("gui.stats.fuel-lore",
                "consumed", Text.duration(s.fuelConsumedMs),
                "active", m.fuelId == null ? t("common.none") : m.fuelId)));
        set(13, Items.named(Material.REDSTONE, t("gui.stats.bonus-name"), tl("gui.stats.bonus-lore",
                "speed", Text.signedPct(b.speedMult() - 1.0), "chance", Text.pct(b.outputChance()),
                "slots", String.valueOf(b.extraSlots()), "fuel", Text.pct(b.fuelUse()), "xp", Text.signedPct(b.xpMult() - 1.0))));
        List<String> up = new ArrayList<>();
        for (String id : m.upgrades) {
            UpgradeDef def = id == null ? null : plugin.items().upgrade(id);
            if (def != null) {
                up.add("&7- &f" + plugin.lang().itemName(lang, "upgrade", def.id(), def.name()));
            }
        }
        if (up.isEmpty()) {
            up.add("&7" + t("common.none"));
        }
        set(14, Items.named(Material.ENCHANTED_BOOK, t("gui.stats.upgrades-name"), up));
        set(15, Items.named(MenuUtil.statusMaterial(m.status), t("gui.status.name", "status", t("status." + m.status.name())),
                tl("gui.status.lore", "status", t("status." + m.status.name()), "reason", t("status." + m.status.name() + "-desc"))));

        // top resources
        List<String> top = new ArrayList<>();
        s.produced.entrySet().stream().sorted(Map.Entry.<Material, Long>comparingByValue(Comparator.reverseOrder())).limit(8)
                .forEach(e -> top.add("&7" + Text.nice(e.getKey().name()) + ": &f" + Text.num(e.getValue())));
        if (top.isEmpty()) {
            top.add("&7" + t("common.none"));
        }
        set(16, Items.named(Material.DIAMOND, t("gui.stats.top-name"), top));

        // history
        List<String> hist = new ArrayList<>();
        List<String> entries = new ArrayList<>(m.history);
        for (int i = entries.size() - 1; i >= 0 && hist.size() < 12; i--) {
            hist.add(formatHistory(entries.get(i)));
        }
        if (hist.isEmpty()) {
            hist.add("&7" + t("common.none"));
        }
        set(22, Items.named(Material.WRITABLE_BOOK, t("gui.stats.history-name"), hist));

        if (back != null) {
            backButton(27, back);
        }
        fillEmpty();
    }

    /** "timestamp|code:arg" -> localized line. */
    private String formatHistory(String raw) {
        int bar = raw.indexOf('|');
        long ts = 0;
        String body = raw;
        if (bar > 0) {
            try {
                ts = Long.parseLong(raw.substring(0, bar));
            } catch (NumberFormatException ignored) {
                ts = 0;
            }
            body = raw.substring(bar + 1);
        }
        int colon = body.indexOf(':');
        String code = colon < 0 ? body : body.substring(0, colon);
        String arg = colon < 0 ? "" : body.substring(colon + 1);
        return "&8" + MenuUtil.date(ts) + " &7" + t("history." + code, "arg", arg);
    }
}
