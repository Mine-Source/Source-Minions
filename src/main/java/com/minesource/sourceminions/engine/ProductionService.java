package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.FullPolicy;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.ResourceDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.registry.ItemRegistry;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Item;

import java.util.List;
import java.util.Random;
import java.util.logging.Level;

/** Turns work into items: picks drops, applies processing, stores them and enforces the full-storage policy. */
public final class ProductionService {

    private final SourceMinionsPlugin plugin;
    private boolean dropFailureWarningLogged;

    public ProductionService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Effective weight of each resource (selective profile and rare multiplier applied). */
    public double[] weights(Minion m, TypeDef t, Bonuses b) {
        List<ResourceDef> res = t.resources;
        boolean selective = false;
        if (b.selective() && !m.selective.isEmpty()) {
            for (ResourceDef r : res) {
                if (m.selective.contains(r.item())) {
                    selective = true;
                    break;
                }
            }
        }
        double[] w = new double[res.size()];
        for (int i = 0; i < w.length; i++) {
            ResourceDef r = res.get(i);
            double v = r.weight() * (r.rare() ? b.rareMult() : 1.0);
            if (selective && !m.selective.contains(r.item())) {
                v = 0;
            }
            w[i] = v;
        }
        return w;
    }

    /** Probability of each resource (sums to 1). */
    public double[] probabilities(Minion m, TypeDef t, Bonuses b) {
        double[] w = weights(m, t, b);
        double sum = 0;
        for (double v : w) {
            sum += v;
        }
        if (sum <= 0) {
            return new double[w.length];
        }
        for (int i = 0; i < w.length; i++) {
            w[i] /= sum;
        }
        return w;
    }

    /** Average items of one harvest (before the extra-drop chance). */
    public double avgAmount(Minion m, TypeDef t, Bonuses b) {
        double[] p = probabilities(m, t, b);
        double avg = 0;
        for (int i = 0; i < p.length; i++) {
            avg += p[i] * t.resources.get(i).avgAmount();
        }
        return avg;
    }

    public Material outputOf(Bonuses b, Material mat) {
        if (b.autoSmelt()) {
            Material sm = plugin.items().smelt(mat);
            if (sm != null) {
                return sm;
            }
        }
        return mat;
    }

    /** With the STOP policy: true if the worst possible harvest still fits. Other policies always have room. */
    public boolean hasRoom(Minion m, TypeDef t, Bonuses b) {
        if (m.fullPolicy != FullPolicy.STOP) {
            return true;
        }
        int rollsMax = (int) Math.ceil(b.outputChance()) + 1;
        double[] w = weights(m, t, b);
        for (int i = 0; i < w.length; i++) {
            if (w[i] <= 0) {
                continue;
            }
            ResourceDef r = t.resources.get(i);
            if (m.vault.roomFor(outputOf(b, r.item())) < (long) r.max() * rollsMax) {
                return false;
            }
        }
        return true;
    }

    public ResourceDef pick(Minion m, TypeDef t, Bonuses b, Random rnd) {
        double[] w = weights(m, t, b);
        double sum = 0;
        for (double v : w) {
            sum += v;
        }
        if (sum <= 0) {
            return t.resources.get(0);
        }
        double roll = rnd.nextDouble() * sum;
        for (int i = 0; i < w.length; i++) {
            roll -= w[i];
            if (roll < 0) {
                return t.resources.get(i);
            }
        }
        return t.resources.get(t.resources.size() - 1);
    }

    /** One live harvest: a weighted resource, extra-drop rolls, xp. */
    public void harvest(Minion m, TypeDef t, Bonuses b, Random rnd) {
        ResourceDef r = pick(m, t, b, rnd);
        int amount = r.min() + (r.max() > r.min() ? rnd.nextInt(r.max() - r.min() + 1) : 0);
        double oc = b.outputChance();
        int rolls = 1 + (int) Math.floor(oc) + (rnd.nextDouble() < oc - Math.floor(oc) ? 1 : 0);
        deliver(m, b, r.item(), (long) amount * rolls, false);
        plugin.progression().addXp(m, t.xpPerAction * t.actionsPerCycle * b.xpMult(), rnd);
    }

    /**
     * Stores production in the minion. Returns the amount accepted by the storage.
     * Used by live harvests and by the offline simulator (offline = true: nothing is dropped in the world).
     */
    public long deliver(Minion m, Bonuses b, Material mat, long amount, boolean offline) {
        if (amount <= 0) {
            return 0;
        }
        Material out = outputOf(b, mat);
        long left = m.vault.addMaterial(out, amount);
        long accepted = amount - left;
        if (left > 0 && m.fullPolicy == FullPolicy.DROP) {
            // Both live and offline overflow use the same durable queue. Live production drains
            // immediately when safe; offline simulation only records it and never touches worlds.
            m.pendingDrops.merge(out, left, ProductionService::saturatingAdd);
            if (!offline) {
                flushPendingDrops(m);
            }
        }
        if (accepted > 0 && b.compact()) {
            compact(m, out);
        }
        long counted = m.fullPolicy == FullPolicy.STOP ? accepted : amount;
        m.stats.addProduced(out, counted, offline);
        PlayerData pd = plugin.store().get(m.owner);
        if (pd != null && counted > 0) {
            pd.produced.merge(out, counted, ProductionService::saturatingAdd);
            pd.totalProduced = saturatingAdd(pd.totalProduced, counted);
        }
        plugin.store().markDirty(m.owner);
        return accepted;
    }

    /**
     * Delivers persisted DROP-policy overflow only while the minion's own chunk is loaded.
     * The per-call item budget bounds entity creation after long offline periods.
     * @return number of items spawned into the world
     */
    public long flushPendingDrops(Minion m) {
        if (m.pendingDrops.isEmpty() || !m.placed) {
            return 0;
        }
        World world = plugin.minions().world(m);
        if (world == null || !world.isChunkLoaded(m.x >> 4, m.z >> 4)) {
            return 0;
        }
        Location location = new Location(world, m.x + 0.5, m.y + 0.3, m.z + 0.5);
        long budget = Math.max(0L, plugin.settings().maxDropItems);
        long spawned = 0;
        try {
            for (Material material : new java.util.ArrayList<>(m.pendingDrops.keySet())) {
                if (budget <= 0) break;
                long pending = m.pendingDrops.getOrDefault(material, 0L);
                if (pending <= 0) {
                    m.pendingDrops.remove(material);
                    continue;
                }
                long remaining = Math.min(pending, budget);
                int maxStack = Math.max(1, material.getMaxStackSize());
                while (remaining > 0) {
                    int stack = (int) Math.min(maxStack, remaining);
                    // Only acknowledge a stack after Bukkit successfully creates its item entity.
                    // If a spawn hook throws midway, already-created stacks are removed from the
                    // in-memory queue and the untouched remainder stays pending for the next pass.
                    Item dropped = world.dropItemNaturally(location, new ItemStack(material, stack));
                    // Bukkit may return the Item instance even when ItemSpawnEvent was cancelled;
                    // cancelled entities are already invalid and must not be acknowledged.
                    if (dropped == null || !dropped.isValid()) {
                        break;
                    }
                    long next = m.pendingDrops.getOrDefault(material, 0L) - stack;
                    if (next <= 0) m.pendingDrops.remove(material);
                    else m.pendingDrops.put(material, next);
                    remaining -= stack;
                    spawned += stack;
                    budget -= stack;
                }
            }
        } catch (RuntimeException ex) {
            // A broken spawn hook must not abort the scheduler tick or skip production accounting.
            // The acknowledged stacks stay removed; the unspawned remainder stays queued.
            if (!dropFailureWarningLogged) {
                dropFailureWarningLogged = true;
                plugin.getLogger().log(Level.WARNING,
                        "A pending DROP batch could not be fully spawned; the remaining items stay queued.", ex);
            }
        } finally {
            if (spawned > 0) {
                m.log("pending-drops:" + spawned);
                plugin.store().markDirty(m.owner);
            }
            if (!m.pendingDrops.isEmpty()) {
                plugin.scheduler().requestDropFlush(m);
            }
        }
        return spawned;
    }


    private static long saturatingAdd(long current, long amount) {
        long safeCurrent = Math.max(0L, current);
        if (amount <= 0) {
            return safeCurrent;
        }
        return Long.MAX_VALUE - safeCurrent < amount ? Long.MAX_VALUE : safeCurrent + amount;
    }

    /** Packs stacked ingredients into their compact form (e.g. 9 ingots -> 1 block). */
    private void compact(Minion m, Material mat) {
        ItemRegistry.Compact rule = plugin.items().compact(mat);
        if (rule == null) {
            return;
        }
        long have = m.vault.count(mat);
        long k = have / rule.amount();
        if (k <= 0 || !m.vault.remove(mat, k * rule.amount())) {
            return;
        }
        long left = m.vault.addMaterial(rule.to(), k);
        if (left > 0) {
            // should be impossible (we freed more room than we need) but never lose items
            m.vault.addMaterial(mat, left * rule.amount());
        }
    }
}
