package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Runtime + persistent state of one minion. Plain data holder: all rules live in
 * the engine / manager services. Fields below the "runtime" marker are never saved.
 */
public final class Minion {

    public static final int HISTORY_MAX = 20;

    // ---------------------------------------------------------------- persistent
    public final UUID id;
    public UUID owner;
    public String typeId;
    public int tier = 1;
    public long xp;
    public int radius = 2;

    public boolean placed;          // false: stored as an item (IN_ITEM)
    public int itemRev;             // bumps every time an item is issued; older items become invalid
    public UUID worldId;
    public String worldName;
    public int x, y, z;
    public float yaw;

    public Vault vault;
    public String fuelId;
    public long fuelRemainingMs;
    public final String[] upgrades;
    public String storageId;
    public Specialization spec = Specialization.NONE;
    public long specChangedAt;
    public AutomationProfile profile = AutomationProfile.BALANCED;
    public final Set<Material> selective = EnumSet.noneOf(Material.class);
    public final Destination dest = new Destination();
    public FullPolicy fullPolicy = FullPolicy.STOP;
    public boolean paused;

    public long createdAt;
    public long lastActivity;
    public long lastUpdate;
    public double carryCycles;
    public long placedMask;         // spots currently holding a block placed by this minion
    public boolean areaOk = true;   // result of the last real area check
    public int liquidSpots;         // cached liquid count (fishing)

    public final MinionStats stats = new MinionStats();
    public final ArrayDeque<String> history = new ArrayDeque<>();

    // ------------------------------------------------------------------- runtime
    public MinionStatus status = MinionStatus.NEW;
    public int version;             // scheduler entry version (lazy deletion)
    public boolean parked = true;   // not scheduled (chunk unloaded, owner offline...)
    public boolean queued;          // has a live entry in the scheduler heap
    public boolean nextBreak;       // place/break alternation
    public long nextDue;
    public long lastScanAt;
    public long lastLogisticsAt;
    public long lastFullAlertAt;
    public UUID standId;
    public final Set<UUID> mobs = new HashSet<>();
    public Bonuses bonusWith;
    public Bonuses bonusWithout;
    public long[] areaChunks;

    public Minion(UUID id, UUID owner, String typeId, int upgradeSlots) {
        this.id = id;
        this.owner = owner;
        this.typeId = typeId;
        this.upgrades = new String[Math.max(0, upgradeSlots)];
        this.vault = new Vault(0);
        this.createdAt = System.currentTimeMillis();
        this.lastActivity = this.createdAt;
        this.lastUpdate = this.createdAt;
    }

    public void invalidate() {
        bonusWith = null;
        bonusWithout = null;
    }

    public void log(String entry) {
        history.addLast(System.currentTimeMillis() + "|" + entry);
        while (history.size() > HISTORY_MAX) {
            history.pollFirst();
        }
    }

    public BlockKey blockKey() {
        return new BlockKey(worldId, x, y, z);
    }

    public ChunkKey chunkKey() {
        return new ChunkKey(worldId, x >> 4, z >> 4);
    }

    public boolean hasUpgrade(String upgradeId) {
        for (String u : upgrades) {
            if (upgradeId.equals(u)) {
                return true;
            }
        }
        return false;
    }

    public int installedUpgrades() {
        int c = 0;
        for (String u : upgrades) {
            if (u != null) {
                c++;
            }
        }
        return c;
    }
}
