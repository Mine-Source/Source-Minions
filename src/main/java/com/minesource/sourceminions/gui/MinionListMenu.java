package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Paginated list of a player's minions. LIST mode opens a minion (remote access) or re-issues a stored
 * one; PICK mode (used by logistics) returns the chosen minion to a callback.
 */
public final class MinionListMenu extends Menu {

    private static final int PER_PAGE = 45;

    private enum Sort { TYPE, TIER, STATUS, STORAGE }

    private final UUID targetOwner;
    private final Menu back;
    private final Minion source;                    // PICK mode only
    private final Consumer<Minion> picker;          // PICK mode only
    private Sort sort = Sort.TYPE;
    private int page;

    /** LIST mode for the viewer's own minions. */
    public MinionListMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        this(plugin, viewer, viewer.getUniqueId(), back, null, null);
    }

    /** LIST mode for another player's minions (admin). */
    public MinionListMenu(SourceMinionsPlugin plugin, Player viewer, UUID owner, Menu back) {
        this(plugin, viewer, owner, back, null, null);
    }

    /** PICK mode: choose another placed minion of the same owner. */
    public MinionListMenu(SourceMinionsPlugin plugin, Player viewer, Menu back, Minion source, Consumer<Minion> picker) {
        this(plugin, viewer, source.owner, back, source, picker);
    }

    private MinionListMenu(SourceMinionsPlugin plugin, Player viewer, UUID owner, Menu back, Minion source, Consumer<Minion> picker) {
        super(plugin, viewer);
        this.targetOwner = owner;
        this.back = back;
        this.source = source;
        this.picker = picker;
    }

    private boolean pickMode() {
        return picker != null;
    }

    @Override
    protected String title() {
        return t(pickMode() ? "gui.list.pick-title" : "gui.list.title");
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    public boolean live() {
        return true;
    }

    private List<Minion> collect(PlayerData pd) {
        List<Minion> list = new ArrayList<>();
        for (Minion m : pd.minions.values()) {
            if (pickMode() && (!m.placed || m == source)) {
                continue;
            }
            list.add(m);
        }
        Comparator<Minion> byType = Comparator.comparing((Minion m) -> m.typeId).thenComparing(m -> -m.tier);
        switch (sort) {
            case TYPE -> list.sort(byType);
            case TIER -> list.sort(Comparator.comparingInt((Minion m) -> -m.tier).thenComparing(byType));
            case STATUS -> list.sort(Comparator.comparingInt((Minion m) -> m.status.ordinal()).thenComparing(byType));
            case STORAGE -> list.sort(Comparator.comparingDouble((Minion m) -> -m.vault.fillRatio()).thenComparing(byType));
        }
        return list;
    }

    @Override
    protected void build() {
        PlayerData pd = plugin.store().get(targetOwner);
        boolean own = viewer.getUniqueId().equals(targetOwner);
        if (pd == null || (!own && !viewer.hasPermission("sourceminions.bypass.access"))) {
            viewer.closeInventory();
            return;
        }
        List<Minion> list = collect(pd);
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= list.size()) {
                break;
            }
            Minion m = list.get(idx);
            TypeDef t = plugin.types().get(m.typeId);
            if (t == null) {
                continue;
            }
            set(i, entry(m, t, own), c -> onEntry(m, c));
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
        set(49, Items.named(Material.HOPPER, t("gui.list.sort-name", "sort", t("gui.list.sort." + sort.name())), tl("gui.list.sort-lore")), c -> {
            click();
            sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
            page = 0;
            refresh();
        });
        int slotLimit = plugin.progression().slotLimit(pd, onlineOwner(pd));
        set(50, Items.named(Material.NAME_TAG, t("gui.list.slots-name"), tl("gui.list.slots-lore",
                "placed", String.valueOf(pd.placedCount()), "limit", String.valueOf(slotLimit), "total", String.valueOf(pd.minions.size()))));
        if (back != null) {
            backButton(46, back);
        }
    }

    private Player onlineOwner(PlayerData pd) {
        return org.bukkit.Bukkit.getPlayer(pd.uuid);
    }

    private ItemStack entry(Minion m, TypeDef t, boolean own) {
        double fill = m.vault.fillRatio();
        List<String> lore = new ArrayList<>(tl("gui.list.entry-lore",
                "tier", String.valueOf(m.tier), "status", t("status." + m.status.name()),
                "bar", Text.bar(fill, 16, "&a", "&8"), "used", String.valueOf(m.vault.used()), "size", String.valueOf(m.vault.size()),
                "where", m.placed ? m.worldName + " " + m.x + "," + m.y + "," + m.z : t("gui.list.stored")));
        if (pickMode()) {
            lore.addAll(tl("gui.list.pick-hint"));
        } else if (m.placed) {
            lore.addAll(tl("gui.list.open-hint"));
        } else if (own) {
            lore.addAll(tl("gui.list.reissue-hint"));
        }
        Material icon = m.placed ? t.icon : Material.CHEST_MINECART;
        if (m.status == MinionStatus.STORAGE_FULL) {
            icon = Material.RED_CONCRETE;
        }
        return Items.named(icon, "&f" + plugin.lang().typeName(lang, t) + " &7T" + m.tier, lore);
    }

    private void onEntry(Minion m, Click c) {
        click();
        if (pickMode()) {
            if (m.placed && m.owner.equals(source.owner)) {
                picker.accept(m);
            }
            return;
        }
        if (m.placed) {
            if (!plugin.minions().can(viewer, m, Access.VIEW)) {
                msg("ops.NO_ACCESS");
                return;
            }
            if (!plugin.settings().remoteMenuAccess && !viewer.hasPermission("sourceminions.remote")
                    && !viewer.hasPermission("sourceminions.bypass.access")) {
                msg("gui.list.remote-denied");
                return;
            }
            new MinionMenu(plugin, viewer, m, this).open();
            return;
        }
        // stored minion: re-issue its item (owner only)
        if (!m.owner.equals(viewer.getUniqueId())) {
            msg("ops.NO_ACCESS");
            return;
        }
        if (viewer.getInventory().firstEmpty() == -1) {
            msg("gui.minion.pickup-noroom");
            return;
        }
        ItemStack item = plugin.minions().reissue(m);
        if (item == null) {
            msg("ops.INVALID_ITEM");
            return;
        }
        Items.give(viewer, item);
        plugin.store().saveSoon(m.owner);
        msg("gui.list.reissued");
        refresh();
    }
}
