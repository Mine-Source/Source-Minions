package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Paginated read-only overview of every minion for server operators. */
public final class AdminMenu extends Menu {

    private static final int PER_PAGE = 45;
    private int page;

    public AdminMenu(SourceMinionsPlugin plugin, Player viewer) {
        super(plugin, viewer);
    }

    @Override
    protected String title() {
        return t("gui.admin.title");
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
        if (!viewer.hasPermission("sourceminions.admin")) {
            viewer.closeInventory();
            return;
        }
        List<Minion> all = new ArrayList<>(plugin.minions().all());
        all.sort(Comparator.comparing((Minion m) -> !m.placed)
                .thenComparingInt(m -> m.status.ordinal())
                .thenComparing(m -> m.typeId)
                .thenComparing(m -> m.owner.toString()));
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));

        for (int slot = 0; slot < PER_PAGE; slot++) {
            int index = page * PER_PAGE + slot;
            if (index >= all.size()) break;
            Minion minion = all.get(index);
            TypeDef type = plugin.types().get(minion.typeId);
            if (type == null) continue;
            PlayerData owner = plugin.store().get(minion.owner);
            String ownerName = owner == null || owner.name == null
                    ? minion.owner.toString().substring(0, 8) : owner.name;
            String where = minion.placed
                    ? minion.worldName + " " + minion.x + "," + minion.y + "," + minion.z
                    : t("gui.list.stored");
            List<String> lore = tl("gui.admin.entry-lore",
                    "id", minion.id.toString().substring(0, 8),
                    "owner", ownerName,
                    "tier", String.valueOf(minion.tier),
                    "status", t("status." + minion.status.name()),
                    "where", where,
                    "used", String.valueOf(minion.vault.used()),
                    "size", String.valueOf(minion.vault.size()),
                    "bar", Text.bar(minion.vault.fillRatio(), 12, "&a", "&8"));
            Material icon = minion.placed ? type.icon : Material.CHEST_MINECART;
            if (minion.status.name().equals("STORAGE_FULL")) icon = Material.RED_CONCRETE;
            set(slot, Items.named(icon, "&f" + plugin.lang().typeName(lang, type) + " &7T" + minion.tier, lore),
                    click -> openEntry(minion, click.right()));
        }

        for (int slot = PER_PAGE; slot < 54; slot++) set(slot, MenuUtil.filler());
        if (page > 0) {
            set(45, Items.named(Material.ARROW, t("gui.prev"),
                    tl("gui.page-lore", "page", String.valueOf(page), "pages", String.valueOf(pages))),
                    click -> { page--; refresh(); });
        }
        set(49, Items.named(Material.BARRIER, t("gui.close"), tl("gui.close-lore")),
                click -> viewer.closeInventory());
        if (page < pages - 1) {
            set(53, Items.named(Material.ARROW, t("gui.next"),
                    tl("gui.page-lore", "page", String.valueOf(page + 2), "pages", String.valueOf(pages))),
                    click -> { page++; refresh(); });
        }
    }

    private void openEntry(Minion minion, boolean teleport) {
        click();
        if (!minion.placed) {
            msg("cmd.admin-not-placed");
            return;
        }
        if (teleport) {
            World world = plugin.minions().world(minion);
            if (world == null || !minion.placed) {
                msg("cmd.admin-not-placed");
                return;
            }
            viewer.teleport(new Location(world, minion.x + 0.5, minion.y + 1, minion.z + 0.5));
            msg("cmd.admin-tp", "id", minion.id.toString().substring(0, 8));
            return;
        }
        new MinionMenu(plugin, viewer, minion, this).open();
    }
}
