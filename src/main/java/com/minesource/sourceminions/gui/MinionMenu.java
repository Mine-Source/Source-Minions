package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.manager.MinionManager.PickupResult;
import com.minesource.sourceminions.engine.EconomyService;
import com.minesource.sourceminions.manager.MinionOps;
import com.minesource.sourceminions.manager.MinionOps.Result;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Cost;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** The control panel of one placed minion. */
public final class MinionMenu extends Menu {

    static final int SLOT_INFO = 4;
    static final int SLOT_TIER = 10;
    static final int SLOT_SPEC = 11;
    static final int SLOT_PROFILE = 12;
    static final int SLOT_STATS = 13;
    static final int SLOT_LOGISTICS = 14;
    static final int SLOT_RECIPE = 15;
    static final int SLOT_STATUS = 16;
    static final int SLOT_SELL = 17;
    static final int SLOT_FUEL = 20;
    static final int SLOT_CHEST = 21;
    static final int[] SLOT_UPGRADES = {22, 23, 24};
    static final int SLOT_STORAGE = 29;
    static final int SLOT_COLLECT = 30;
    static final int SLOT_PAUSE = 31;
    static final int SLOT_POLICY = 32;
    static final int SLOT_BACK = 45;
    static final int SLOT_PICKUP = 53;

    private final UUID minionId;
    private final Menu back;

    public MinionMenu(SourceMinionsPlugin plugin, Player viewer, Minion m, Menu back) {
        super(plugin, viewer);
        this.minionId = m.id;
        this.back = back;
    }

    private Minion minion() {
        return plugin.minions().get(minionId);
    }

    @Override
    protected String title() {
        Minion m = minion();
        TypeDef t = m == null ? null : plugin.types().get(m.typeId);
        return t == null ? "Minion" : t("gui.minion.title", "type", plugin.lang().typeName(lang, t), "tier", String.valueOf(m.tier));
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
        Minion m = minion();
        TypeDef t = m == null ? null : plugin.types().get(m.typeId);
        if (m == null || t == null || !m.placed || !plugin.minions().can(viewer, m, Access.VIEW)) {
            viewer.closeInventory();
            return;
        }
        Bonuses b = plugin.bonuses().current(m);
        boolean canUpgrade = plugin.minions().can(viewer, m, Access.UPGRADE);

        buildInfo(m, t, b);
        buildButtons(m, t, b, canUpgrade);
        buildSell(m);
        buildSockets(m, t);
        buildStorageRow(m, t);

        if (back != null) {
            backButton(SLOT_BACK, back);
        }
        if (plugin.minions().can(viewer, m, Access.OWNER)) {
            set(SLOT_PICKUP, Items.named(Material.RED_BED, t("gui.minion.pickup"), tl("gui.minion.pickup-lore")), c -> {
                if (!c.shift()) {
                    msg("gui.minion.pickup-confirm");
                    return;
                }
                PickupResult r = plugin.minions().pickup(viewer, m);
                switch (r) {
                    case OK -> {
                        msg("gui.minion.picked-up");
                        viewer.closeInventory();
                    }
                    case NO_ROOM -> msg("gui.minion.pickup-noroom");
                    case AREA_UNLOADED -> msg("gui.minion.pickup-area-unloaded");
                    case ECONOMY_PENDING -> msg("ops.ECONOMY_PENDING");
                    default -> msg("ops.INVALID_ITEM");
                }
            });
        }
        fillEmpty();
    }

    // ------------------------------------------------------------------- info
    private void buildInfo(Minion m, TypeDef t, Bonuses b) {
        int level = plugin.progression().level(m.xp);
        long[] pr = plugin.progression().progress(m.xp);
        String owner = plugin.store().get(m.owner) == null ? "?" : plugin.store().get(m.owner).name;
        List<String> lore = tl("gui.minion.info-lore",
                "type", plugin.lang().typeName(lang, t),
                "category", t("category." + t.category.name()),
                "tier", String.valueOf(m.tier), "maxtier", String.valueOf(t.maxTier()),
                "level", String.valueOf(level), "xpbar", MenuUtil.xpBar(plugin, m.xp),
                "owner", owner, "world", String.valueOf(m.worldName),
                "x", String.valueOf(m.x), "y", String.valueOf(m.y), "z", String.valueOf(m.z),
                "delay", Text.dec(plugin.bonuses().delayMs(m, t, b) / 1000.0),
                "speed", Text.signedPct(b.speedMult() - 1.0),
                "created", MenuUtil.date(m.createdAt), "last", MenuUtil.date(m.lastActivity));
        set(SLOT_INFO, Items.named(t.icon, t("gui.minion.info-name", "type", plugin.lang().typeName(lang, t)), lore));
        if (pr.length == 0) {
            return;
        }
    }

    private void buildButtons(Minion m, TypeDef t, Bonuses b, boolean canUpgrade) {
        // tier upgrade (quick upgrade: one click)
        Cost next = t.costTo(m.tier + 1);
        if (next == null) {
            set(SLOT_TIER, Items.named(Material.NETHER_STAR, t("gui.tier.max-name"), tl("gui.tier.max-lore")));
        } else {
            int have = Items.count(viewer, next.material());
            boolean ok = have >= next.amount();
            List<String> lore = tl("gui.tier.lore",
                    "next", String.valueOf(m.tier + 1),
                    "delay-now", Text.dec(t.delaySeconds(m.tier)), "delay-next", Text.dec(t.delaySeconds(m.tier + 1)),
                    "slots-now", String.valueOf(t.slots(m.tier)), "slots-next", String.valueOf(t.slots(m.tier + 1)),
                    "item", Text.nice(next.material().name()), "cost", Text.num(next.amount()), "have", Text.num(have),
                    "color", ok ? "&a" : "&c");
            set(SLOT_TIER, Items.named(ok ? Material.ANVIL : Material.BARRIER, t("gui.tier.name", "next", String.valueOf(m.tier + 1)), lore), c -> {
                click();
                reply(plugin.ops().upgradeTier(viewer, m), "gui.tier.done");
                refresh();
            });
        }
        set(SLOT_SPEC, Items.named(Material.ENCHANTED_BOOK, t("gui.spec.button"), tl("gui.spec.button-lore", "current",
                t("spec." + m.spec.name()))), c -> {
            click();
            new SpecMenu(plugin, viewer, m, this).open();
        });
        set(SLOT_PROFILE, Items.named(Material.COMPARATOR, t("gui.profile.button"), tl("gui.profile.button-lore", "current",
                t("profile." + m.profile.name()))), c -> {
            click();
            new ProfileMenu(plugin, viewer, m, this).open();
        });
        set(SLOT_STATS, Items.named(Material.BOOK, t("gui.stats.button"), tl("gui.stats.button-lore")), c -> {
            click();
            new MinionStatsMenu(plugin, viewer, m, this).open();
        });
        set(SLOT_LOGISTICS, Items.named(Material.HOPPER, t("gui.logistics.button"), tl("gui.logistics.button-lore",
                "dest", t("dest." + m.dest.type.name()))), c -> {
            click();
            new LogisticsMenu(plugin, viewer, m, this).open();
        });
        set(SLOT_RECIPE, Items.named(Material.CRAFTING_TABLE, t("gui.recipe.button"), tl("gui.recipe.button-lore")), c -> {
            click();
            new RecipeMenu(plugin, viewer, t, this).open();
        });
        List<String> status = new ArrayList<>(tl("gui.status.lore", "status", t("status." + m.status.name()),
                "reason", t("status." + m.status.name() + "-desc")));
        set(SLOT_STATUS, Items.named(MenuUtil.statusMaterial(m.status), t("gui.status.name", "status", t("status." + m.status.name())), status));
    }

    private void buildSell(Minion m) {
        if (!plugin.economy().enabled() || !plugin.minions().can(viewer, m, Access.OWNER)) {
            return;
        }
        set(SLOT_SELL, Items.named(Material.GOLD_INGOT, t("gui.sell.name"), tl("gui.sell.lore")), c -> {
            click();
            EconomyService.SaleResult result = plugin.economy().sell(viewer, m);
            switch (result.status()) {
                case OK -> msg("gui.sell.done", "items", String.valueOf(result.items()),
                        "gross", String.format(java.util.Locale.ROOT, "%.2f", result.gross()),
                        "tax", String.format(java.util.Locale.ROOT, "%.2f", result.tax()),
                        "net", String.format(java.util.Locale.ROOT, "%.2f", result.net()));
                case UNAVAILABLE -> msg("cmd.sell-unavailable");
                case NOTHING -> msg("cmd.sell-nothing");
                case PAYOUT_LIMIT -> msg("cmd.sell-limit");
                case FAILED -> msg("cmd.sell-failed");
                case DISABLED -> msg("cmd.sell-disabled");
                case NO_ACCESS -> msg("ops.NO_ACCESS");
            }
            refresh();
        });
    }

    // ---------------------------------------------------------------- sockets
    private void buildSockets(Minion m, TypeDef t) {
        // fuel
        FuelDef fuel = plugin.items().fuel(m.fuelId);
        if (fuel != null) {
            ItemStack it = plugin.itemFactory().fuel(fuel);
            String left = fuel.permanent() ? t("common.permanent") : Text.duration((long) (m.fuelRemainingMs / Math.max(0.1, plugin.bonuses().current(m).fuelUse())));
            set(SLOT_FUEL, MenuUtil.withLore(it, tl("gui.fuel.active-lore", "left", left)), c -> {
                click();
                if (!Items.isEmpty(c.cursor())) {
                    insertFromCursor(c, stack -> plugin.ops().insertFuel(viewer, m, stack), "gui.fuel.inserted");
                } else {
                    reply(plugin.ops().removeFuel(viewer, m, c.shift() || c.right()), "gui.fuel.removed");
                }
                refresh();
            });
        } else {
            set(SLOT_FUEL, Items.named(Material.FURNACE, t("gui.fuel.empty-name"), tl("gui.fuel.empty-lore")), c -> {
                click();
                insertFromCursor(c, stack -> plugin.ops().insertFuel(viewer, m, stack), "gui.fuel.inserted");
                refresh();
            });
        }
        // extra storage chest
        var chest = m.storageId == null ? null : plugin.settings().storages.get(m.storageId);
        if (chest != null) {
            set(SLOT_CHEST, MenuUtil.withLore(plugin.itemFactory().storage(chest), tl("gui.chest.active-lore")), c -> {
                click();
                reply(plugin.ops().removeChest(viewer, m), "gui.chest.removed");
                refresh();
            });
        } else {
            set(SLOT_CHEST, Items.named(Material.CHEST, t("gui.chest.empty-name"), tl("gui.chest.empty-lore")), c -> {
                click();
                insertFromCursor(c, stack -> plugin.ops().insertChest(viewer, m, stack), "gui.chest.inserted");
                refresh();
            });
        }
        // upgrades
        for (int i = 0; i < m.upgrades.length && i < SLOT_UPGRADES.length; i++) {
            final int idx = i;
            UpgradeDef def = plugin.items().upgrade(m.upgrades[i]);
            if (def != null) {
                set(SLOT_UPGRADES[i], MenuUtil.withLore(plugin.itemFactory().upgrade(def), tl("gui.upgrade.active-lore")), c -> {
                    click();
                    reply(plugin.ops().removeUpgrade(viewer, m, idx), "gui.upgrade.removed");
                    refresh();
                });
            } else {
                set(SLOT_UPGRADES[i], Items.named(Material.LIGHT_GRAY_STAINED_GLASS_PANE, t("gui.upgrade.empty-name", "n", String.valueOf(i + 1)),
                        tl("gui.upgrade.empty-lore")), c -> {
                    click();
                    insertFromCursor(c, stack -> plugin.ops().insertUpgrade(viewer, m, idx, stack), "gui.upgrade.inserted");
                    refresh();
                });
            }
        }
    }

    /** Uses ONE item of the cursor stack through an operation; the operation validates, we update the cursor. */
    private void insertFromCursor(Click c, Function<ItemStack, Result> op, String okKey) {
        if (Items.isEmpty(c.cursor())) {
            msg("gui.socket.hint");
            return;
        }
        ItemStack copy = c.cursor().clone();
        Result r = op.apply(copy);
        if (r == Result.OK) {
            viewer.setItemOnCursor(copy.getAmount() > 0 ? copy : null);
        }
        reply(r, okKey);
    }

    @Override
    protected void onBottomShiftClick(ItemStack clicked, int slot) {
        Minion m = minion();
        ItemFactory.Info info = plugin.itemFactory().read(clicked);
        if (m == null || info == null) {
            msg("gui.socket.hint");
            return;
        }
        ItemStack copy = clicked.clone();
        Result r;
        String ok;
        switch (info.kind()) {
            case FUEL -> {
                r = plugin.ops().insertFuel(viewer, m, copy);
                ok = "gui.fuel.inserted";
            }
            case UPGRADE -> {
                r = plugin.ops().insertUpgrade(viewer, m, -1, copy);
                ok = "gui.upgrade.inserted";
            }
            case STORAGE -> {
                r = plugin.ops().insertChest(viewer, m, copy);
                ok = "gui.chest.inserted";
            }
            default -> {
                msg("gui.socket.hint");
                return;
            }
        }
        if (r == Result.OK) {
            viewer.getInventory().setItem(slot, copy.getAmount() > 0 ? copy : null);
        }
        reply(r, ok);
        refresh();
    }

    // ---------------------------------------------------------------- storage
    private void buildStorageRow(Minion m, TypeDef t) {
        Bonuses b = plugin.bonuses().current(m);
        double perHour = plugin.bonuses().itemsPerHour(m, t, b);
        long free = m.vault.freeCapacityItems();
        String eta = perHour <= 0 ? "-" : (free <= 0 ? t("gui.storage.full") : Text.duration((long) (free / perHour * 3_600_000.0)));
        set(SLOT_STORAGE, Items.named(Material.CHEST, t("gui.storage.name"), tl("gui.storage.lore",
                "used", String.valueOf(m.vault.used()), "size", String.valueOf(m.vault.size()),
                "bar", Text.bar(m.vault.fillRatio(), 20, "&a", "&8"), "eta", eta, "rate", Text.num((long) perHour))), c -> {
            click();
            new StorageMenu(plugin, viewer, m, this).open();
        });
        set(SLOT_COLLECT, Items.named(Material.HOPPER_MINECART, t("gui.collect.name"), tl("gui.collect.lore")), c -> {
            click();
            int[] moved = new int[1];
            Result r = plugin.ops().collectAll(viewer, m, moved);
            if (r == Result.OK) {
                msg("gui.collect.done", "n", Text.num(moved[0]));
            } else {
                reply(r, "gui.collect.done");
            }
            refresh();
        });
        set(SLOT_PAUSE, Items.named(m.paused ? Material.RED_DYE : Material.LIME_DYE, t(m.paused ? "gui.pause.resume" : "gui.pause.pause"),
                tl("gui.pause.lore")), c -> {
            click();
            reply(plugin.ops().togglePause(viewer, m), "gui.pause.done");
            refresh();
        });
        set(SLOT_POLICY, Items.named(Material.PAPER, t("gui.policy.name", "policy", t("policy." + m.fullPolicy.name())),
                tl("gui.policy.lore", "desc", t("policy." + m.fullPolicy.name() + "-desc"))), c -> {
            click();
            reply(plugin.ops().setFullPolicy(viewer, m, m.fullPolicy.next()), "gui.policy.done");
            refresh();
        });
    }

    private void reply(Result r, String okKey) {
        if (r == Result.OK) {
            msg(okKey);
        } else {
            msg("ops." + r.name());
        }
    }

    /** Kept for symmetry with other menus. */
    MinionOps ops() {
        return plugin.ops();
    }
}
