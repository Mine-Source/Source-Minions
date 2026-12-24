package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Trusted players of the viewer: click to remove; the second page adds online players. */
public final class TrustedMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final Menu back;
    private boolean addMode;
    private int page;

    public TrustedMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        super(plugin, viewer);
        this.back = back;
    }

    @Override
    protected String title() {
        return t(addMode ? "gui.trusted.add-title" : "gui.trusted.title");
    }

    @Override
    protected int rows() {
        return 6;
    }

    private String nameOf(UUID id) {
        PlayerData d = plugin.store().get(id);
        if (d != null && d.name != null) {
            return d.name;
        }
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.getName() != null ? op.getName() : id.toString().substring(0, 8);
    }

    @Override
    protected void build() {
        if (!plugin.settings().sharingEnabled) {
            viewer.closeInventory();
            return;
        }
        PlayerData pd = plugin.store().getOrCreate(viewer.getUniqueId(), viewer.getName());
        List<UUID> entries = new ArrayList<>();
        if (addMode) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getUniqueId().equals(viewer.getUniqueId()) && !pd.trusted.contains(p.getUniqueId())) {
                    entries.add(p.getUniqueId());
                }
            }
        } else {
            entries.addAll(pd.trusted);
        }
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= entries.size()) {
                break;
            }
            UUID id = entries.get(idx);
            String name = nameOf(id);
            if (addMode) {
                set(i, Items.named(Material.PLAYER_HEAD, "&a" + name, tl("gui.trusted.add-lore")), c -> {
                    click();
                    pd.trusted.add(id);
                    plugin.store().markDirty(pd.uuid);
                    msg("cmd.trust-added", "player", name);
                    addMode = false;
                    page = 0;
                    refresh();
                });
            } else {
                set(i, Items.named(Material.PLAYER_HEAD, "&f" + name, tl("gui.trusted.remove-lore")), c -> {
                    click();
                    pd.trusted.remove(id);
                    plugin.store().markDirty(pd.uuid);
                    msg("cmd.trust-removed", "player", name);
                    refresh();
                });
            }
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
        set(49, Items.named(addMode ? Material.BOOK : Material.EMERALD, t(addMode ? "gui.trusted.show-list" : "gui.trusted.add-button"),
                tl("gui.trusted.toggle-lore")), c -> {
            click();
            addMode = !addMode;
            page = 0;
            refresh();
        });
        if (back != null) {
            backButton(46, back);
        }
    }
}
