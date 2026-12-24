package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.manager.MinionOps.Result;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.Vault;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** Paginated view of a minion's storage or of the player depot. Clicking a stack withdraws it. */
public final class StorageMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final UUID minionId;      // null in depot mode
    private final UUID depotOwner;    // null in minion mode
    private final Menu back;
    private int page;

    public StorageMenu(SourceMinionsPlugin plugin, Player viewer, Minion m, Menu back) {
        super(plugin, viewer);
        this.minionId = m.id;
        this.depotOwner = null;
        this.back = back;
    }

    public StorageMenu(SourceMinionsPlugin plugin, Player viewer, PlayerData depotOf, Menu back) {
        super(plugin, viewer);
        this.minionId = null;
        this.depotOwner = depotOf.uuid;
        this.back = back;
    }

    private boolean depotMode() {
        return minionId == null;
    }

    private Vault vault() {
        if (depotMode()) {
            PlayerData pd = plugin.store().get(depotOwner);
            return pd == null ? null : pd.depot;
        }
        Minion m = plugin.minions().get(minionId);
        return m == null ? null : m.vault;
    }

    private boolean allowed() {
        if (depotMode()) {
            return viewer.getUniqueId().equals(depotOwner) || viewer.hasPermission("sourceminions.bypass.access");
        }
        Minion m = plugin.minions().get(minionId);
        return m != null && plugin.minions().can(viewer, m, Access.COLLECT);
    }

    @Override
    protected String title() {
        return t(depotMode() ? "gui.depot.title" : "gui.storage.title");
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    public boolean live() {
        return true;
    }

    @Override
    protected void build() {
        Vault v = vault();
        if (v == null || !allowed()) {
            viewer.closeInventory();
            return;
        }
        int pages = Math.max(1, (v.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= v.size()) {
                break;
            }
            ItemStack s = v.get(idx);
            if (Items.isEmpty(s)) {
                continue;
            }
            final int slot = idx;
            set(i, MenuUtil.withLore(s, tl("gui.storage.item-lore")), c -> {
                click();
                withdraw(slot);
                refresh();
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
        set(49, Items.named(Material.PAPER, t("gui.storage.summary"), tl("gui.storage.summary-lore",
                "used", String.valueOf(v.used()), "size", String.valueOf(v.size()), "items", Text.num(v.totalItems()),
                "bar", Text.bar(v.fillRatio(), 20, "&a", "&8"), "page", String.valueOf(page + 1), "pages", String.valueOf(pages))));
        set(48, Items.named(Material.HOPPER_MINECART, t("gui.collect.name"), tl("gui.collect.lore")), c -> {
            click();
            collectAll();
            refresh();
        });
        if (depotMode()) {
            set(50, Items.named(Material.CHEST_MINECART, t("gui.depot.deposit-name"), tl("gui.depot.deposit-lore")));
        }
        if (back != null) {
            backButton(46, back);
        }
    }

    private void withdraw(int slot) {
        if (!depotMode()) {
            Minion m = plugin.minions().get(minionId);
            Result r = m == null ? Result.INVALID_ITEM : plugin.ops().takeSlot(viewer, m, slot);
            if (r != Result.OK) {
                msg("ops." + r.name());
            }
            return;
        }
        PlayerData pd = plugin.store().get(depotOwner);
        ItemStack s = pd.depot.get(slot);
        if (Items.isEmpty(s)) {
            return;
        }
        ItemStack left = Items.give(viewer, s);
        if (left != null && left.getAmount() == s.getAmount()) {
            msg("ops.NO_ROOM");
            return;
        }
        pd.depot.set(slot, left);
        plugin.store().markDirty(pd.uuid);
    }

    private void collectAll() {
        if (!depotMode()) {
            Minion m = plugin.minions().get(minionId);
            int[] moved = new int[1];
            Result r = m == null ? Result.INVALID_ITEM : plugin.ops().collectAll(viewer, m, moved);
            if (r == Result.OK) {
                msg("gui.collect.done", "n", Text.num(moved[0]));
            } else {
                msg("ops." + r.name());
            }
            return;
        }
        PlayerData pd = plugin.store().get(depotOwner);
        int moved = 0;
        for (int i = 0; i < pd.depot.size(); i++) {
            ItemStack s = pd.depot.get(i);
            if (Items.isEmpty(s)) {
                continue;
            }
            int before = s.getAmount();
            ItemStack left = Items.give(viewer, s);
            moved += before - (left == null ? 0 : left.getAmount());
            pd.depot.set(i, left);
        }
        plugin.store().markDirty(pd.uuid);
        if (moved > 0) {
            msg("gui.collect.done", "n", Text.num(moved));
        } else {
            msg("ops.NO_ROOM");
        }
    }

    /** Depot only: shift-click an item in your inventory to store it. */
    @Override
    protected void onBottomShiftClick(ItemStack clicked, int slot) {
        if (!depotMode() || !allowed()) {
            return;
        }
        PlayerData pd = plugin.store().get(depotOwner);
        ItemStack left = pd.depot.add(clicked.clone());
        viewer.getInventory().setItem(slot, left);
        plugin.store().markDirty(pd.uuid);
        if (left != null) {
            msg("gui.depot.full");
        }
        refresh();
    }
}
