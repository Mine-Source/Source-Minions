package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.model.Destination;
import com.minesource.sourceminions.model.Minion;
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

/**
 * Distribution rules of one minion: destination (none / player depot / another minion / a container
 * nearby), a material filter (whitelist or blacklist) and a manual "send now" button.
 */
public final class LogisticsMenu extends Menu {

    private static final int MAX_FILTER = 18;
    private static final int FILTER_START = 27;

    private final UUID minionId;
    private final Menu back;

    public LogisticsMenu(SourceMinionsPlugin plugin, Player viewer, Minion m, Menu back) {
        super(plugin, viewer);
        this.minionId = m.id;
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.logistics.title");
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    public boolean live() {
        return true;
    }

    private boolean allowed(Minion m) {
        return plugin.minions().can(viewer, m, Access.UPGRADE);
    }

    @Override
    protected void build() {
        Minion m = plugin.minions().get(minionId);
        TypeDef type = m == null ? null : plugin.types().get(m.typeId);
        if (m == null || type == null || !m.placed || !plugin.minions().can(viewer, m, Access.VIEW)) {
            viewer.closeInventory();
            return;
        }
        Destination d = m.dest;
        boolean edit = allowed(m);

        set(4, Items.named(Material.HOPPER, t("gui.logistics.info-name"), tl("gui.logistics.info-lore",
                "dest", describe(m), "mode", t(d.whitelist ? "gui.logistics.whitelist" : "gui.logistics.blacklist"),
                "auto", plugin.bonuses().current(m).autoDeposit() ? t("common.yes") : t("common.no"))));

        destButton(10, Material.BARRIER, Destination.Type.NONE, d, edit, () -> {
            d.type = Destination.Type.NONE;
            saved(m);
        });
        destButton(11, Material.ENDER_CHEST, Destination.Type.DEPOT, d, edit, () -> {
            d.type = Destination.Type.DEPOT;
            saved(m);
        });
        destButton(12, Material.MINECART, Destination.Type.MINION, d, edit, () ->
                new MinionListMenu(plugin, viewer, this, m, target -> {
                    d.type = Destination.Type.MINION;
                    d.targetMinion = target.id;
                    saved(m);
                    msg("gui.logistics.set");
                    this.open();
                }).open());
        if (plugin.settings().allowContainers) {
            destButton(13, Material.CHEST, Destination.Type.CONTAINER, d, edit, () -> {
                plugin.menus().startLinking(viewer, m.id);
                viewer.closeInventory();
                msg("gui.logistics.link-prompt", "radius", String.valueOf(plugin.settings().containerRadius));
            });
        }

        set(15, Items.named(d.whitelist ? Material.WHITE_BANNER : Material.BLACK_BANNER,
                t("gui.logistics.mode-name", "mode", t(d.whitelist ? "gui.logistics.whitelist" : "gui.logistics.blacklist")),
                tl("gui.logistics.mode-lore")), c -> {
            if (!edit) {
                msg("ops.NO_ACCESS");
                return;
            }
            click();
            d.whitelist = !d.whitelist;
            saved(m);
            refresh();
        });
        set(16, Items.named(Material.HOPPER_MINECART, t("gui.logistics.send-name"), tl("gui.logistics.send-lore")), c -> {
            if (!plugin.minions().can(viewer, m, Access.COLLECT)) {
                msg("ops.NO_ACCESS");
                return;
            }
            click();
            if (!d.active()) {
                msg("gui.logistics.no-dest");
                return;
            }
            int moved = plugin.logistics().transfer(m, plugin.settings().logisticsMaxItems);
            msg(moved > 0 ? "gui.logistics.sent" : "gui.logistics.nothing-sent", "n", Text.num(moved));
            refresh();
        });

        // quick toggles with the resources this minion produces
        set(18, Items.named(Material.PAPER, t("gui.logistics.resources-name"), tl("gui.logistics.resources-lore")));
        int slot = 19;
        for (ResourceDef r : type.resources) {
            if (slot > 26) {
                break;
            }
            boolean listed = d.filter.contains(r.item());
            ItemStack it = Items.named(r.item(), (listed ? "&a" : "&7") + Text.nice(r.item().name()),
                    tl(listed ? "gui.logistics.in-filter" : "gui.logistics.not-in-filter"));
            set(slot++, it, c -> {
                toggle(m, r.item(), edit);
            });
        }

        // current filter
        int i = FILTER_START;
        for (Material mat : d.filter) {
            if (i >= FILTER_START + MAX_FILTER) {
                break;
            }
            set(i++, Items.named(mat, "&f" + Text.nice(mat.name()), tl("gui.logistics.filter-remove")), c -> toggle(m, mat, edit));
        }
        set(49, Items.named(Material.LAVA_BUCKET, t("gui.logistics.clear-name"), tl("gui.logistics.clear-lore")), c -> {
            if (!edit) {
                msg("ops.NO_ACCESS");
                return;
            }
            click();
            d.filter.clear();
            saved(m);
            refresh();
        });
        set(48, Items.named(Material.SPYGLASS, t("gui.logistics.hint-name"), tl("gui.logistics.hint-lore")));
        if (back != null) {
            backButton(45, back);
        }
        fillEmpty();
    }

    private void destButton(int slot, Material icon, Destination.Type type, Destination d, boolean edit, Runnable apply) {
        boolean current = d.type == type;
        ItemStack it = Items.named(icon, (current ? "&a" : "&7") + t("dest." + type.name()), tl("dest." + type.name() + "-desc"));
        if (current) {
            var meta = it.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            it.setItemMeta(meta);
        }
        set(slot, it, c -> {
            if (!edit) {
                msg("ops.NO_ACCESS");
                return;
            }
            click();
            apply.run();
            refresh();
        });
    }

    private void toggle(Minion m, Material mat, boolean edit) {
        if (!edit) {
            msg("ops.NO_ACCESS");
            return;
        }
        click();
        Destination d = m.dest;
        if (!d.filter.remove(mat)) {
            if (d.filter.size() >= MAX_FILTER) {
                msg("gui.logistics.filter-full");
                return;
            }
            d.filter.add(mat);
        }
        saved(m);
        refresh();
    }

    @Override
    protected void onBottomShiftClick(ItemStack clicked, int slot) {
        Minion m = plugin.minions().get(minionId);
        if (m != null) {
            toggle(m, clicked.getType(), allowed(m));
        }
    }

    private void saved(Minion m) {
        plugin.store().markDirty(m.owner);
    }

    private String describe(Minion m) {
        Destination d = m.dest;
        String base = t("dest." + d.type.name());
        return switch (d.type) {
            case MINION -> {
                Minion target = d.targetMinion == null ? null : plugin.minions().get(d.targetMinion);
                TypeDef tt = target == null ? null : plugin.types().get(target.typeId);
                yield base + (target == null ? " &c(?)" : " &7(" + (tt == null ? target.typeId : plugin.lang().typeName(lang, tt))
                        + " " + target.x + "," + target.y + "," + target.z + ")");
            }
            case CONTAINER -> base + " &7(" + d.cx + "," + d.cy + "," + d.cz + ")";
            default -> base;
        };
    }

    /** Names used by other menus. */
    static List<String> filterNames(Destination d) {
        List<String> out = new ArrayList<>();
        for (Material mat : d.filter) {
            out.add(Text.nice(mat.name()));
        }
        return out;
    }
}
