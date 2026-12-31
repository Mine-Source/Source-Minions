package com.minesource.sourceminions.manager;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.model.AutomationProfile;
import com.minesource.sourceminions.model.Cost;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.FullPolicy;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.SpecDef;
import com.minesource.sourceminions.model.Specialization;
import com.minesource.sourceminions.model.StorageDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.model.UpgradePreset;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every player action on a minion (sockets, tiers, specialization, collecting...) as small
 * transactional operations: they validate first, mutate second, and either complete or change nothing.
 * Menus only translate the Result into a message.
 */
public final class MinionOps {

    public enum Result {
        OK, NO_ACCESS, INVALID_ITEM, WRONG_CATEGORY, MIN_TIER, GROUP_CONFLICT, DUPLICATE, NO_FREE_SOCKET, OCCUPIED,
        FUEL_ACTIVE, NO_ROOM, WOULD_LOSE_ITEMS, MAX_TIER, MISSING_ITEMS, SPEC_LOCKED, SPEC_COOLDOWN, NOTHING, EMPTY_SOCKET,
        TYPE_UNKNOWN, ECONOMY_PENDING
    }

    private final SourceMinionsPlugin plugin;

    public MinionOps(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    private void changed(Minion m) {
        m.invalidate();
        plugin.store().markDirty(m.owner);
    }

    // ------------------------------------------------------------------ fuel
    /** Consumes ONE unit of `stack` on success. */
    public Result insertFuel(Player p, Minion m, ItemStack stack) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        ItemFactory.Info info = plugin.itemFactory().read(stack, ItemFactory.Kind.FUEL);
        FuelDef def = info == null ? null : plugin.items().fuel(info.id());
        if (def == null) {
            return Result.INVALID_ITEM;
        }
        FuelDef current = plugin.items().fuel(m.fuelId);
        if (current != null) {
            if (!current.permanent() && m.fuelRemainingMs > 0) {
                return Result.FUEL_ACTIVE;
            }
            if (current.permanent()) {
                ItemStack back = plugin.itemFactory().fuel(current);
                if (!Items.hasRoom(p, back)) {
                    return Result.NO_ROOM;
                }
                Items.give(p, back);
            }
        }
        stack.setAmount(stack.getAmount() - 1);
        m.fuelId = def.id();
        m.fuelRemainingMs = def.permanent() ? 0 : def.durationMs();
        m.log("fuel:" + def.id());
        changed(m);
        return Result.OK;
    }

    /** Permanent fuel is returned as an item; temporary fuel is only discarded with confirmLoss. */
    public Result removeFuel(Player p, Minion m, boolean confirmLoss) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        FuelDef f = plugin.items().fuel(m.fuelId);
        if (m.fuelId == null) {
            return Result.EMPTY_SOCKET;
        }
        if (f != null && f.permanent()) {
            ItemStack back = plugin.itemFactory().fuel(f);
            if (!Items.hasRoom(p, back)) {
                return Result.NO_ROOM;
            }
            Items.give(p, back);
        } else if (m.fuelRemainingMs > 0 && !confirmLoss) {
            return Result.FUEL_ACTIVE;
        }
        m.fuelId = null;
        m.fuelRemainingMs = 0;
        m.log("fuel-removed");
        changed(m);
        return Result.OK;
    }

    // -------------------------------------------------------------- upgrades
    /** slot < 0 picks the first free socket. Consumes ONE unit of `stack` on success. */
    public Result insertUpgrade(Player p, Minion m, int slot, ItemStack stack) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null) {
            return Result.TYPE_UNKNOWN;
        }
        ItemFactory.Info info = plugin.itemFactory().read(stack, ItemFactory.Kind.UPGRADE);
        UpgradeDef def = info == null ? null : plugin.items().upgrade(info.id());
        if (def == null) {
            return Result.INVALID_ITEM;
        }
        if (!def.allows(t.category, t.id)) {
            return Result.WRONG_CATEGORY;
        }
        if (m.tier < def.minTier()) {
            return Result.MIN_TIER;
        }
        if (m.hasUpgrade(def.id())) {
            return Result.DUPLICATE;
        }
        if (def.group() != null) {
            for (String u : m.upgrades) {
                UpgradeDef other = plugin.items().upgrade(u);
                if (other != null && def.group().equals(other.group())) {
                    return Result.GROUP_CONFLICT;
                }
            }
        }
        int target = slot;
        if (target < 0) {
            for (int i = 0; i < m.upgrades.length; i++) {
                if (m.upgrades[i] == null) {
                    target = i;
                    break;
                }
            }
            if (target < 0) {
                return Result.NO_FREE_SOCKET;
            }
        } else if (target >= m.upgrades.length) {
            return Result.NO_FREE_SOCKET;
        } else if (m.upgrades[target] != null) {
            return Result.OCCUPIED;
        }
        stack.setAmount(stack.getAmount() - 1);
        m.upgrades[target] = def.id();
        m.log("upgrade-add:" + def.id());
        changed(m);
        plugin.minions().refreshCapacity(m);
        return Result.OK;
    }

    /**
     * Installs the missing members of a named preset as one inventory/minion transaction.
     * Existing matching upgrades are kept; conflicting upgrades are never silently removed.
     */
    public Result applyUpgradePreset(Player p, Minion m, String presetId) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        UpgradePreset preset = plugin.items().preset(presetId);
        if (preset == null) {
            return Result.INVALID_ITEM;
        }
        TypeDef type = plugin.types().get(m.typeId);
        if (type == null) {
            return Result.TYPE_UNKNOWN;
        }

        java.util.Set<String> groups = new java.util.HashSet<>();
        for (String installed : m.upgrades) {
            UpgradeDef current = plugin.items().upgrade(installed);
            if (current != null && current.group() != null) groups.add(current.group());
        }

        java.util.List<String> missing = new java.util.ArrayList<>();
        for (String id : preset.upgrades()) {
            UpgradeDef def = plugin.items().upgrade(id);
            if (def == null) return Result.INVALID_ITEM;
            if (!def.allows(type.category, type.id)) return Result.WRONG_CATEGORY;
            if (m.tier < def.minTier()) return Result.MIN_TIER;
            if (m.hasUpgrade(id)) continue;
            if (def.group() != null && !groups.add(def.group())) return Result.GROUP_CONFLICT;
            missing.add(id);
        }
        if (missing.isEmpty()) return Result.NOTHING;

        int free = 0;
        for (String installed : m.upgrades) if (installed == null) free++;
        if (missing.size() > free) return Result.NO_FREE_SOCKET;

        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null) contents[i] = contents[i].clone();
        }
        for (String id : missing) {
            boolean consumed = false;
            for (int i = 0; i < contents.length; i++) {
                ItemFactory.Info info = plugin.itemFactory().read(contents[i], ItemFactory.Kind.UPGRADE);
                if (info == null || !id.equalsIgnoreCase(info.id())) continue;
                int amount = contents[i].getAmount();
                if (amount <= 1) contents[i] = null;
                else contents[i].setAmount(amount - 1);
                consumed = true;
                break;
            }
            if (!consumed) return Result.MISSING_ITEMS;
        }

        // All requirements and sockets were validated before either side is mutated.
        p.getInventory().setStorageContents(contents);
        for (String id : missing) {
            for (int slot = 0; slot < m.upgrades.length; slot++) {
                if (m.upgrades[slot] == null) {
                    m.upgrades[slot] = id;
                    break;
                }
            }
            m.log("upgrade-preset:" + preset.id() + ":" + id);
        }
        changed(m);
        plugin.minions().refreshCapacity(m);
        return Result.OK;
    }

    public Result removeUpgrade(Player p, Minion m, int slot) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        if (slot < 0 || slot >= m.upgrades.length || m.upgrades[slot] == null) {
            return Result.EMPTY_SOCKET;
        }
        String id = m.upgrades[slot];
        UpgradeDef def = plugin.items().upgrade(id);
        TypeDef t = plugin.types().get(m.typeId);
        if (def == null || t == null) {
            return Result.INVALID_ITEM;
        }
        ItemStack back = plugin.itemFactory().upgrade(def);
        if (!Items.hasRoom(p, back)) {
            return Result.NO_ROOM;
        }
        m.upgrades[slot] = null;
        m.invalidate();
        if (!m.vault.canResize(plugin.bonuses().capacity(m, t))) {
            m.upgrades[slot] = id;      // would drop stored items: undo, nothing changed
            m.invalidate();
            return Result.WOULD_LOSE_ITEMS;
        }
        Items.give(p, back);
        m.log("upgrade-remove:" + id);
        changed(m);
        plugin.minions().refreshCapacity(m);
        return Result.OK;
    }

    // ------------------------------------------------------------ extra chest
    public Result insertChest(Player p, Minion m, ItemStack stack) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        ItemFactory.Info info = plugin.itemFactory().read(stack, ItemFactory.Kind.STORAGE);
        StorageDef def = info == null ? null : plugin.settings().storages.get(info.id());
        if (def == null) {
            return Result.INVALID_ITEM;
        }
        if (m.storageId != null) {
            return Result.OCCUPIED;
        }
        stack.setAmount(stack.getAmount() - 1);
        m.storageId = def.id();
        m.log("chest-add:" + def.id());
        changed(m);
        plugin.minions().refreshCapacity(m);
        return Result.OK;
    }

    public Result removeChest(Player p, Minion m) {
        if (!plugin.minions().can(p, m, Access.INSERT)) {
            return Result.NO_ACCESS;
        }
        if (m.storageId == null) {
            return Result.EMPTY_SOCKET;
        }
        StorageDef def = plugin.settings().storages.get(m.storageId);
        TypeDef t = plugin.types().get(m.typeId);
        if (def == null || t == null) {
            return Result.INVALID_ITEM;
        }
        ItemStack back = plugin.itemFactory().storage(def);
        if (!Items.hasRoom(p, back)) {
            return Result.NO_ROOM;
        }
        String id = m.storageId;
        m.storageId = null;
        m.invalidate();
        if (!m.vault.canResize(plugin.bonuses().capacity(m, t))) {
            m.storageId = id;
            m.invalidate();
            return Result.WOULD_LOSE_ITEMS;
        }
        Items.give(p, back);
        m.log("chest-remove:" + id);
        changed(m);
        plugin.minions().refreshCapacity(m);
        return Result.OK;
    }

    // ------------------------------------------------------------------ tier
    public Result upgradeTier(Player p, Minion m) {
        if (!plugin.minions().can(p, m, Access.UPGRADE)) {
            return Result.NO_ACCESS;
        }
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null) {
            return Result.TYPE_UNKNOWN;
        }
        Cost cost = t.costTo(m.tier + 1);
        if (cost == null) {
            return Result.MAX_TIER;
        }
        if (Items.count(p, cost.material()) < cost.amount()) {
            return Result.MISSING_ITEMS;
        }
        if (!Items.take(p, cost.material(), cost.amount())) {
            return Result.MISSING_ITEMS;
        }
        m.tier++;
        m.log("tier:" + m.tier);
        changed(m);
        plugin.minions().refreshCapacity(m);
        plugin.progression().discover(plugin.store().getOrCreate(m.owner, null), t.id, m.tier);
        plugin.stands().refresh(m);
        return Result.OK;
    }

    // --------------------------------------------------------- specialization
    public Result setSpecialization(Player p, Minion m, Specialization target) {
        if (!plugin.minions().can(p, m, Access.UPGRADE)) {
            return Result.NO_ACCESS;
        }
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null) {
            return Result.TYPE_UNKNOWN;
        }
        if (target == m.spec) {
            return Result.NOTHING;
        }
        long now = System.currentTimeMillis();
        SpecDef def = target == Specialization.NONE ? null : plugin.settings().specs.get(target);
        if (target != Specialization.NONE && def == null) {
            return Result.INVALID_ITEM;
        }
        if (def != null && m.tier < def.minTier()) {
            return Result.SPEC_LOCKED;
        }
        SpecDef cur = m.spec == Specialization.NONE ? null : plugin.settings().specs.get(m.spec);
        if (cur != null && now - m.specChangedAt < cur.cooldownMs()) {
            return Result.SPEC_COOLDOWN;
        }
        Map<Material, Long> aggregatedCost = new LinkedHashMap<>();
        if (def != null) {
            for (Cost c : def.cost()) {
                long total = aggregatedCost.getOrDefault(c.material(), 0L) + c.amount();
                if (total > Integer.MAX_VALUE) {
                    return Result.MISSING_ITEMS;
                }
                aggregatedCost.put(c.material(), total);
            }
            for (Map.Entry<Material, Long> entry : aggregatedCost.entrySet()) {
                if (Items.count(p, entry.getKey()) < entry.getValue()) {
                    return Result.MISSING_ITEMS;
                }
            }
        }
        Specialization old = m.spec;
        m.spec = target;
        m.invalidate();
        if (!m.vault.canResize(plugin.bonuses().capacity(m, t))) {
            m.spec = old;
            m.invalidate();
            return Result.WOULD_LOSE_ITEMS;
        }
        for (Map.Entry<Material, Long> entry : aggregatedCost.entrySet()) {
            // The full aggregated cost was checked before any mutation; no inventory event can
            // interleave this synchronous operation.
            if (!Items.take(p, entry.getKey(), entry.getValue().intValue())) {
                throw new IllegalStateException("Specialization cost changed during a synchronous transaction");
            }
        }
        m.specChangedAt = now;
        m.log("spec:" + target.name());
        changed(m);
        plugin.minions().refreshCapacity(m);
        return Result.OK;
    }

    // -------------------------------------------------------- profile / policy
    public Result setProfile(Player p, Minion m, AutomationProfile profile) {
        if (!plugin.minions().can(p, m, Access.UPGRADE)) {
            return Result.NO_ACCESS;
        }
        m.profile = profile;
        m.log("profile:" + profile.name());
        changed(m);
        return Result.OK;
    }

    public Result setFullPolicy(Player p, Minion m, FullPolicy policy) {
        if (!plugin.minions().can(p, m, Access.UPGRADE)) {
            return Result.NO_ACCESS;
        }
        m.fullPolicy = policy;
        changed(m);
        return Result.OK;
    }

    public Result togglePause(Player p, Minion m) {
        if (!plugin.minions().can(p, m, Access.UPGRADE)) {
            return Result.NO_ACCESS;
        }
        m.paused = !m.paused;
        if (m.paused) {
            plugin.scheduler().park(m, MinionStatus.PAUSED);
        } else {
            m.lastUpdate = System.currentTimeMillis();   // paused time is not production time
            plugin.scheduler().wake(m);
        }
        changed(m);
        return Result.OK;
    }

    // --------------------------------------------------------------- collecting
    /** Moves everything that fits into the player's inventory. */
    public Result collectAll(Player p, Minion m, int[] movedOut) {
        if (!plugin.minions().can(p, m, Access.COLLECT)) {
            return Result.NO_ACCESS;
        }
        if (plugin.economy().hasPendingSale(m)) return Result.ECONOMY_PENDING;
        if (m.vault.isEmpty()) {
            return Result.NOTHING;
        }
        int moved = 0;
        for (int i = 0; i < m.vault.size(); i++) {
            ItemStack s = m.vault.get(i);
            if (Items.isEmpty(s)) {
                continue;
            }
            int before = s.getAmount();
            ItemStack left = Items.give(p, s);
            if (left == null) {
                m.vault.set(i, null);
                moved += before;
            } else {
                moved += before - left.getAmount();
                m.vault.set(i, left);
            }
        }
        if (movedOut != null && movedOut.length > 0) {
            movedOut[0] = moved;
        }
        if (moved <= 0) {
            return Result.NO_ROOM;
        }
        if (m.status == MinionStatus.STORAGE_FULL) {
            m.status = MinionStatus.WORKING;
        }
        m.log("collect:" + moved);
        plugin.store().markDirty(m.owner);
        if (!m.parked) {
            plugin.scheduler().wake(m);
        }
        return Result.OK;
    }

    /** Withdraws the stack of one storage slot. */
    public Result takeSlot(Player p, Minion m, int slot) {
        if (!plugin.minions().can(p, m, Access.COLLECT)) {
            return Result.NO_ACCESS;
        }
        if (plugin.economy().hasPendingSale(m)) return Result.ECONOMY_PENDING;
        ItemStack s = m.vault.get(slot);
        if (Items.isEmpty(s)) {
            return Result.EMPTY_SOCKET;
        }
        ItemStack left = Items.give(p, s);
        if (left != null && left.getAmount() == s.getAmount()) {
            return Result.NO_ROOM;
        }
        m.vault.set(slot, left);
        plugin.store().markDirty(m.owner);
        return Result.OK;
    }
}
