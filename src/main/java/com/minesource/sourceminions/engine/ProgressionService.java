package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.PlayerData;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.Random;

/** Minion levels (xp), player slots and the discovery collection. */
public final class ProgressionService {

    private static final String SLOT_PERM = "sourceminions.slots.";
    private final SourceMinionsPlugin plugin;

    public ProgressionService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public static String key(String typeId, int tier) {
        return typeId + ":" + tier;
    }

    // ----------------------------------------------------------------- levels
    public int level(long xp) {
        Settings s = plugin.settings();
        int lvl = 1;
        double need = s.xpBase;
        double rem = Math.max(0L, xp);
        while (lvl < s.maxLevel && rem >= need) {
            rem -= need;
            lvl++;
            need *= s.xpGrowth;
        }
        return lvl;
    }

    /** {xp into current level, xp needed for next level (0 = max level)}. */
    public long[] progress(long xp) {
        Settings s = plugin.settings();
        int lvl = 1;
        double need = s.xpBase;
        double rem = Math.max(0L, xp);
        while (lvl < s.maxLevel && rem >= need) {
            rem -= need;
            lvl++;
            need *= s.xpGrowth;
        }
        return new long[]{(long) rem, lvl >= s.maxLevel ? 0 : (long) Math.ceil(need)};
    }

    /** Adds xp with probabilistic rounding. Invalidates cached bonuses on level up. Returns true on level up. */
    public boolean addXp(Minion m, double amount, Random rnd) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return false;
        }
        if (amount >= Long.MAX_VALUE) {
            return addXpRaw(m, Long.MAX_VALUE);
        }
        long gain = (long) amount;
        if (rnd.nextDouble() < amount - gain) {
            gain++;
        }
        return addXpRaw(m, gain);
    }

    public boolean addXpRaw(Minion m, long gain) {
        if (gain <= 0) {
            return false;
        }
        long current = Math.max(0L, m.xp);
        int before = level(current);
        m.xp = Long.MAX_VALUE - current < gain ? Long.MAX_VALUE : current + gain;
        int after = level(m.xp);
        if (after != before) {
            m.invalidate();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ slots
    public int discoverySlots(PlayerData pd) {
        Settings s = plugin.settings();
        return Math.min(s.discoverySlotCap, pd.discovered.size() / s.discoveriesPerSlot);
    }

    public int permissionSlots(Player p) {
        if (p == null) {
            return 0;
        }
        int best = 0;
        for (PermissionAttachmentInfo info : p.getEffectivePermissions()) {
            if (!info.getValue()) {
                continue;
            }
            String perm = info.getPermission();
            if (perm.startsWith(SLOT_PERM)) {
                try {
                    best = Math.max(best, Integer.parseInt(perm.substring(SLOT_PERM.length())));
                } catch (NumberFormatException ignored) {
                    // wildcard or documentation node
                }
            }
        }
        return best;
    }

    /** Total simultaneous placed minions allowed. Pass the online player (if any) to include permission slots. */
    public int slotLimit(PlayerData pd, Player online) {
        Settings s = plugin.settings();
        int auto = s.baseSlots + discoverySlots(pd) + collectionSlots(pd);
        int total = Math.max(auto, permissionSlots(online)) + pd.bonusSlots;
        return Math.min(s.maxSlots, Math.max(0, total));
    }

    // ------------------------------------------------------------- collection
    /** Number of resource-production milestones reached; each grants one additional slot. */
    public int collectionSlots(PlayerData pd) {
        Settings s = plugin.settings();
        if (!s.collectionEnabled) {
            return 0;
        }
        long produced = Math.max(0L, pd.totalProduced);
        int reached = 0;
        for (long milestone : s.collectionSlotMilestones) {
            if (produced < milestone) {
                break;
            }
            reached++;
        }
        long materialTierCount = totalMaterialCollectionTiers(pd);
        for (long milestone : s.collectionMaterialSlotMilestones) {
            if (materialTierCount < milestone) break;
            reached++;
        }
        return reached;
    }

    /** Number of collection tiers reached for one material, based on lifetime production. */
    public int materialCollectionTier(PlayerData pd, Material material) {
        if (!plugin.settings().collectionEnabled || material == null) return 0;
        long produced = Math.max(0L, pd.produced.getOrDefault(material, 0L));
        int tier = 0;
        for (long milestone : plugin.settings().collectionMaterialMilestones) {
            if (produced < milestone) break;
            tier++;
        }
        return tier;
    }

    /** Total material collection tiers reached across all produced resources. */
    public long totalMaterialCollectionTiers(PlayerData pd) {
        if (!plugin.settings().collectionEnabled) return 0;
        long total = 0;
        for (Material material : pd.produced.keySet()) {
            total += materialCollectionTier(pd, material);
        }
        return total;
    }

    /** Number of additional slots unlocked by aggregate material collection tiers. */
    public int materialCollectionSlotRewards(PlayerData pd) {
        if (!plugin.settings().collectionEnabled) return 0;
        long tiers = totalMaterialCollectionTiers(pd);
        int rewards = 0;
        for (long milestone : plugin.settings().collectionMaterialSlotMilestones) {
            if (tiers < milestone) break;
            rewards++;
        }
        return rewards;
    }

    /** Next resource milestone, or zero when disabled/all milestones are complete. */
    public long nextCollectionMilestone(PlayerData pd) {
        Settings s = plugin.settings();
        if (!s.collectionEnabled) {
            return 0;
        }
        long produced = Math.max(0L, pd.totalProduced);
        for (long milestone : s.collectionSlotMilestones) {
            if (produced < milestone) {
                return milestone;
            }
        }
        return 0;
    }

    /** Next aggregate material-tier reward threshold, or zero when disabled/completed. */
    public long nextMaterialCollectionSlotMilestone(PlayerData pd) {
        Settings s = plugin.settings();
        if (!s.collectionEnabled) return 0;
        long tiers = totalMaterialCollectionTiers(pd);
        for (long milestone : s.collectionMaterialSlotMilestones) {
            if (tiers < milestone) return milestone;
        }
        return 0;
    }

    /** Registers a (type,tier) as discovered. Returns true when it is new. */
    public boolean discover(PlayerData pd, String typeId, int tier) {
        boolean added = pd.discovered.add(key(typeId, tier));
        if (added) {
            plugin.store().markDirty(pd.uuid);
        }
        return added;
    }
}
