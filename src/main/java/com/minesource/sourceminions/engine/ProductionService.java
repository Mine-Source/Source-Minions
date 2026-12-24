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

import java.util.List;
import java.util.Random;

/** Turns work into items: picks drops, applies processing, stores them and enforces the full-storage policy. */
public final class ProductionService {

    private final SourceMinionsPlugin plugin;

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
            if (offline) {
                // Offline catch-up must never touch worlds. Persist overflow until the minion's
                // own chunk is loaded again, then drain it in bounded batches.
                m.pendingDrops.merge(out, left, Long::sum);
            } else {
                dropInWorld(m, out, left);
            }
        }
        if (accepted > 0 && b.compact()) {
            compact(m, out);
        }
        long counted = m.fullPolicy == FullPolicy.STOP ? accepted : amount;
        m.stats.addProduced(out, counted, offline);
        PlayerData pd = plugin.store().get(m.owner);
        if (pd != null && counted > 0) {
            pd.produced.merge(out, counted, Long::sum);
            pd.totalProduced += counted;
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
        long budget = plugin.settings().maxDropItems;
        long spawned = 0;
        for (Material material : new java.util.ArrayList<>(m.pendingDrops.keySet())) {
            if (budget <= 0) break;
            long pending = m.pendingDrops.getOrDefault(material, 0L);
            long batch = Math.min(pending, budget);
            int maxStack = material.getMaxStackSize();
            long remaining = batch;
            while (remaining > 0) {
                int stack = (int) Math.min(maxStack, remaining);
                world.dropItemNaturally(location, new ItemStack(material, stack));
                remaining -= stack;
            }
            long left = pending - batch;
            if (left <= 0) m.pendingDrops.remove(material);
            else m.pendingDrops.put(material, left);
            spawned += batch;
            budget -= batch;
        }
        if (spawned > 0) {
            m.log("pending-drops:" + spawned);
            plugin.store().markDirty(m.owner);
        }
        return spawned;
    }

    private void dropInWorld(Minion m, Material mat, long left) {
        World w = plugin.minions().world(m);
        if (w == null || !w.isChunkLoaded(m.x >> 4, m.z >> 4)) {
            return;
        }
        Location loc = new Location(w, m.x + 0.5, m.y + 0.3, m.z + 0.5);
        long n = Math.min(left, plugin.settings().maxDropItems);
        int max = mat.getMaxStackSize();
        while (n > 0) {
            int k = (int) Math.min(max, n);
            w.dropItemNaturally(loc, new ItemStack(mat, k));
            n -= k;
        }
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
