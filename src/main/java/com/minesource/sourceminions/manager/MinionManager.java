package com.minesource.sourceminions.manager;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.engine.ProtectionService;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.model.BlockKey;
import com.minesource.sourceminions.model.ChunkKey;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import com.minesource.sourceminions.util.Blocks;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Owns the in-memory index of minions and every lifecycle operation: place, pick up, delete,
 * transfer, chunk and owner events. All state changes that matter for duplication safety live here.
 */
public final class MinionManager {

    public enum PlaceResult {
        OK, NO_PERMISSION, TYPE_UNKNOWN, WORLD_DISABLED, PROTECTED, SLOT_LIMIT, WORLD_LIMIT, OWNER_CHUNK_LIMIT, ISLAND_LIMIT, CHUNK_LIMIT, OCCUPIED, DUPLICATE, NOT_OWNER, INVALID
    }

    public enum Access { VIEW, COLLECT, INSERT, UPGRADE, OWNER }

    private final SourceMinionsPlugin plugin;
    private final Map<UUID, Minion> all = new HashMap<>();
    private final Map<ChunkKey, List<Minion>> byChunk = new HashMap<>();
    private final Map<BlockKey, Minion> positions = new HashMap<>();
    private final Map<BlockKey, Minion> workBlocks = new HashMap<>();
    private final Map<ChunkKey, Integer> ownChunkCount = new HashMap<>();

    public MinionManager(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- queries
    public Minion get(UUID id) {
        return id == null ? null : all.get(id);
    }

    public Collection<Minion> all() {
        return all.values();
    }

    public int size() {
        return all.size();
    }

    public int placedTotal() {
        return positions.size();
    }

    public World world(Minion m) {
        return m.worldId == null ? null : Bukkit.getWorld(m.worldId);
    }

    public Minion at(Block b) {
        return positions.get(BlockKey.of(b));
    }

    public List<Minion> of(UUID owner) {
        PlayerData pd = plugin.store().get(owner);
        return pd == null ? List.of() : new ArrayList<>(pd.minions.values());
    }

    public Minion workBlockOwner(Block b) {
        return workBlocks.get(BlockKey.of(b));
    }

    public void registerWorkBlock(Minion m, Block b) {
        workBlocks.put(BlockKey.of(b), m);
    }

    public void unregisterWorkBlock(Block b) {
        workBlocks.remove(BlockKey.of(b));
    }

    public boolean can(Player p, Minion m, Access a) {
        if (p.hasPermission("sourceminions.bypass.access") || m.owner.equals(p.getUniqueId())
                || (a == Access.VIEW && p.hasPermission("sourceminions.admin"))) {
            return true;
        }
        Settings s = plugin.settings();
        PlayerData od = plugin.store().get(m.owner);
        if (!s.sharingEnabled || od == null || !od.trusted.contains(p.getUniqueId())) {
            return false;
        }
        return switch (a) {
            case VIEW -> true;
            case COLLECT -> s.trustedCollect;
            case INSERT -> s.trustedInsert;
            case UPGRADE -> s.trustedUpgrade;
            case OWNER -> false;
        };
    }

    // --------------------------------------------------------------- indexing
    private void index(Minion m) {
        all.put(m.id, m);
        if (!m.placed) {
            return;
        }
        m.areaChunks = Area.chunks(m);
        for (long k : m.areaChunks) {
            byChunk.computeIfAbsent(new ChunkKey(m.worldId, Area.unpackX(k), Area.unpackZ(k)), x -> new ArrayList<>()).add(m);
        }
        positions.put(m.blockKey(), m);
        ownChunkCount.merge(m.chunkKey(), 1, Integer::sum);
        long mask = m.placedMask;
        for (int idx = 0; idx < Area.spotCount(m.radius); idx++) {
            if ((mask & (1L << idx)) != 0) {
                workBlocks.put(new BlockKey(m.worldId, m.x + Area.dx(m.radius, idx), m.y, m.z + Area.dz(m.radius, idx)), m);
            }
        }
    }

    private void unindex(Minion m) {
        if (m.areaChunks != null && m.worldId != null) {
            for (long k : m.areaChunks) {
                ChunkKey ck = new ChunkKey(m.worldId, Area.unpackX(k), Area.unpackZ(k));
                List<Minion> l = byChunk.get(ck);
                if (l != null) {
                    l.remove(m);
                    if (l.isEmpty()) {
                        byChunk.remove(ck);
                    }
                }
            }
        }
        if (m.worldId != null) {
            if (positions.remove(m.blockKey(), m)) {
                ownChunkCount.merge(m.chunkKey(), -1, Integer::sum);
            }
            workBlocks.values().removeIf(v -> v == m);
        }
        m.areaChunks = null;
    }

    /** Called once after the data files are loaded. */
    public void initialize() {
        int placed = 0;
        for (PlayerData pd : plugin.store().all()) {
            for (Minion m : pd.minions.values()) {
                sanitize(m);
                index(m);
                if (m.placed) {
                    placed++;
                }
            }
        }
        plugin.getLogger().info("Indexed " + all.size() + " minions (" + placed + " placed).");
        for (Minion m : all.values()) {
            if (m.placed) {
                World w = world(m);
                if (w != null && w.isChunkLoaded(m.x >> 4, m.z >> 4)) {
                    plugin.scheduler().requestStand(m);
                    plugin.production().flushPendingDrops(m);
                }
                plugin.scheduler().wake(m);
            }
        }
    }

    /** Repairs states that cannot be valid (unknown fuel, impossible amounts). Never deletes items. */
    private boolean sanitize(Minion m) {
        String oldFuel = m.fuelId;
        long oldFuelRemaining = m.fuelRemainingMs;
        int oldTier = m.tier;
        int oldRadius = m.radius;
        int oldVaultSize = m.vault.size();
        Map<Material, Long> oldPending = new HashMap<>(m.pendingDrops);

        if (m.fuelId != null && plugin.items().fuel(m.fuelId) == null) {
            m.fuelId = null;
            m.fuelRemainingMs = 0;
        }
        if (m.fuelId != null) {
            var fuel = plugin.items().fuel(m.fuelId);
            if (fuel == null || (!fuel.permanent() && m.fuelRemainingMs <= 0)) {
                m.fuelId = null;
                m.fuelRemainingMs = 0;
            }
        } else if (m.fuelRemainingMs != 0) {
            m.fuelRemainingMs = 0;
        }
        m.radius = Area.clampRadius(m.radius);
        m.pendingDrops.entrySet().removeIf(entry -> entry.getKey() == null || entry.getKey().isAir()
                || entry.getValue() == null || entry.getValue() <= 0);

        TypeDef t = plugin.types().get(m.typeId);
        if (t != null) {
            m.tier = Math.max(1, Math.min(m.tier, t.maxTier()));
            int cap = plugin.bonuses().capacity(m, t);
            if (cap > m.vault.size()) m.vault.resize(cap);
        }
        return !java.util.Objects.equals(oldFuel, m.fuelId) || oldFuelRemaining != m.fuelRemainingMs
                || oldTier != m.tier || oldRadius != m.radius || oldVaultSize != m.vault.size()
                || !oldPending.equals(m.pendingDrops);
    }

    /** Safe repair of one persisted minion; only invalid metadata is normalized and storage only grows. */
    public boolean repair(Minion minion) {
        if (minion == null) return false;
        minion.invalidate();
        boolean changed = sanitize(minion);
        if (changed) {
            minion.log("admin-repair");
            plugin.store().markDirty(minion.owner);
        }
        return changed;
    }

    /** Repairs every loaded minion and returns the number of records that actually changed. */
    public int repairAll() {
        int repaired = 0;
        for (Minion minion : new ArrayList<>(all.values())) {
            if (repair(minion)) repaired++;
        }
        return repaired;
    }

    /** Re-applies the capacity after tier / upgrade / specialization / chest changes. Growth only. */
    public void refreshCapacity(Minion m) {
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null) {
            return;
        }
        int cap = plugin.bonuses().capacity(m, t);
        if (cap > m.vault.size()) {
            m.vault.resize(cap);
        } else if (cap < m.vault.size() && m.vault.canResize(cap)) {
            m.vault.resize(cap);
        }
    }

    /** Capacity the minion would have with a different state; used to refuse removals that would drop items. */
    public boolean canShrinkTo(Minion m, int newCapacity) {
        return m.vault.canResize(newCapacity) || newCapacity >= m.vault.size();
    }

    // ------------------------------------------------------------------ place
    public PlaceResult place(Player p, ItemFactory.Info info, Location target) {
        if (!p.hasPermission("sourceminions.place")) {
            return PlaceResult.NO_PERMISSION;
        }
        TypeDef t = plugin.types().get(info.id());
        if (t == null) {
            return PlaceResult.TYPE_UNKNOWN;
        }
        Settings s = plugin.settings();
        World w = target.getWorld();
        if (w == null || !s.worldAllowed(w.getName())) {
            return PlaceResult.WORLD_DISABLED;
        }
        Block spot = target.getBlock();
        if (!plugin.protection().canBuild(p, spot)) {
            return PlaceResult.PROTECTED;
        }
        BlockKey key = BlockKey.of(spot);
        if (positions.containsKey(key) || !(spot.getType().isAir() || Blocks.replaceable(spot))
                || !(spot.getRelative(0, 1, 0).getType().isAir() || spot.getRelative(0, 1, 0).isPassable())) {
            return PlaceResult.OCCUPIED;
        }
        PlayerData placer = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
        if (!p.hasPermission("sourceminions.bypass.limit")) {
            Integer worldLimit = s.maxPerWorld.get(w.getName().toLowerCase(java.util.Locale.ROOT));
            if (worldLimit != null) {
                int inWorld = 0;
                for (Minion existing : placer.minions.values()) {
                    if (existing.placed && w.getUID().equals(existing.worldId)) inWorld++;
                }
                if (inWorld >= worldLimit) return PlaceResult.WORLD_LIMIT;
            }
        }
        if (!p.hasPermission("sourceminions.bypass.limit") && s.maxPerIsland > 0) {
            ProtectionService.IslandLookup targetIsland = plugin.protection().islandAt(spot.getLocation());
            if (targetIsland.failed()) return PlaceResult.PROTECTED;
            if (targetIsland.key() != null) {
                int islandCount = 0;
                for (Minion existing : placer.minions.values()) {
                    if (!existing.placed || !w.getUID().equals(existing.worldId)) continue;
                    Location existingLocation = new Location(w,
                            existing.x + 0.5, existing.y + 0.5, existing.z + 0.5);
                    ProtectionService.IslandLookup existingIsland = plugin.protection().islandAt(existingLocation);
                    if (existingIsland.failed()) return PlaceResult.PROTECTED;
                    if (targetIsland.key().equals(existingIsland.key())) islandCount++;
                }
                if (islandCount >= s.maxPerIsland) return PlaceResult.ISLAND_LIMIT;
            }
        }
        ChunkKey ck = new ChunkKey(w.getUID(), spot.getX() >> 4, spot.getZ() >> 4);
        if (!p.hasPermission("sourceminions.bypass.limit") && s.maxPerOwnerChunk > 0) {
            int ownerChunkCount = 0;
            for (Minion existing : placer.minions.values()) {
                if (existing.placed && w.getUID().equals(existing.worldId)
                        && (existing.x >> 4) == (spot.getX() >> 4)
                        && (existing.z >> 4) == (spot.getZ() >> 4)) {
                    ownerChunkCount++;
                }
            }
            if (ownerChunkCount >= s.maxPerOwnerChunk) return PlaceResult.OWNER_CHUNK_LIMIT;
        }
        if (ownChunkCount.getOrDefault(ck, 0) >= s.maxPerChunk && !p.hasPermission("sourceminions.bypass.limit")) {
            return PlaceResult.CHUNK_LIMIT;
        }

        Minion m;
        boolean fresh = info.uid() == null;
        if (fresh) {
            if (overLimit(p, placer)) {
                return PlaceResult.SLOT_LIMIT;
            }
            m = new Minion(UUID.randomUUID(), p.getUniqueId(), t.id, s.upgradeSlots);
            m.tier = Math.max(1, Math.min(t.maxTier(), info.tier()));
            m.radius = s.areaRadius;
            m.fullPolicy = s.defaultFullPolicy;
            m.vault = new com.minesource.sourceminions.model.Vault(plugin.bonuses().capacity(m, t));
        } else {
            m = all.get(info.uid());
            if (m == null || m.placed || m.itemRev != info.rev() || !m.typeId.equals(t.id)) {
                // unknown record, already placed somewhere, or an outdated copy of the item
                return m == null ? PlaceResult.INVALID : PlaceResult.DUPLICATE;
            }
            boolean mine = m.owner.equals(p.getUniqueId());
            if (!mine && !s.allowTransfer) {
                return PlaceResult.NOT_OWNER;
            }
            if (overLimit(p, placer)) {
                return PlaceResult.SLOT_LIMIT;
            }
            if (!mine) {
                PlayerData old = plugin.store().get(m.owner);
                if (old != null) {
                    old.minions.remove(m.id);
                    plugin.store().markDirty(old.uuid);
                }
                m.owner = p.getUniqueId();
                m.dest.type = com.minesource.sourceminions.model.Destination.Type.NONE;
                m.log("transferred:" + p.getName());
            }
        }

        // ---- commit (last steps, nothing below can reasonably fail)
        m.worldId = w.getUID();
        m.worldName = w.getName();
        m.x = spot.getX();
        m.y = spot.getY();
        m.z = spot.getZ();
        m.yaw = Math.round((p.getLocation().getYaw() + 180f) / 45f) * 45f;
        m.placed = true;
        m.itemRev++;
        m.paused = false;
        m.placedMask = 0;
        m.nextBreak = false;
        long now = System.currentTimeMillis();
        m.lastUpdate = now;
        m.lastActivity = now;
        m.carryCycles = 0;
        m.status = MinionStatus.NEW;
        placer.minions.put(m.id, m);
        m.log(fresh ? "placed" : "placed-again");
        index(m);
        plugin.runner().evaluate(m, t, w);
        plugin.production().flushPendingDrops(m);
        plugin.progression().discover(placer, t.id, m.tier);
        plugin.store().markDirty(p.getUniqueId());
        plugin.scheduler().requestStand(m);
        plugin.scheduler().wake(m);
        return PlaceResult.OK;
    }

    private boolean overLimit(Player p, PlayerData pd) {
        if (p.hasPermission("sourceminions.bypass.limit")) {
            return false;
        }
        return pd.placedCount() >= plugin.progression().slotLimit(pd, p);
    }

    // ----------------------------------------------------------------- pickup
    public enum PickupResult { OK, NO_ROOM, NOT_PLACED, TYPE_UNKNOWN, AREA_UNLOADED, ECONOMY_PENDING }

    /** Turns a placed minion back into an item that carries ALL of its data (it stays in the owner's record). */
    public PickupResult pickup(Player p, Minion m) {
        if (plugin.economy().hasPendingSale(m)) return PickupResult.ECONOMY_PENDING;
        if (!m.placed) {
            return PickupResult.NOT_PLACED;
        }
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null) {
            return PickupResult.TYPE_UNKNOWN;
        }
        World world = world(m);
        if (world == null) return PickupResult.AREA_UNLOADED;
        if (m.areaChunks == null) m.areaChunks = Area.chunks(m);
        if (!Area.allLoaded(world, m.areaChunks)) return PickupResult.AREA_UNLOADED;

        ItemStack item = plugin.itemFactory().minion(t, m.tier, m.id, m.itemRev + 1);
        if (!Items.hasRoom(p, item)) {
            return PickupResult.NO_ROOM;
        }
        if (!detach(m)) return PickupResult.AREA_UNLOADED;
        m.itemRev++;
        m.log("picked-up");
        Items.give(p, item);
        plugin.store().markDirty(m.owner);
        plugin.store().saveSoon(m.owner);
        return PickupResult.OK;
    }

    /** Stored minions can be re-issued as a new item; every older copy of the item becomes invalid. */
    public ItemStack reissue(Minion m) {
        TypeDef t = plugin.types().get(m.typeId);
        if (t == null || m.placed) {
            return null;
        }
        m.itemRev++;
        plugin.store().markDirty(m.owner);
        return plugin.itemFactory().minion(t, m.tier, m.id, m.itemRev);
    }

    /** Removes a minion from the world but keeps its record (state: stored as item). */
    private boolean detach(Minion m) {
        World w = world(m);
        if (w == null) return false;
        if (m.areaChunks == null) m.areaChunks = Area.chunks(m);
        if (!Area.allLoaded(w, m.areaChunks)) return false;

        TypeDef t = plugin.types().get(m.typeId);
        for (int idx = 0; idx < Area.spotCount(m.radius); idx++) {
            if ((m.placedMask & (1L << idx)) != 0) {
                Block b = Area.spot(w, m, idx);
                if (t != null && b.getType() == t.block) {
                    b.setType(Material.AIR, false);
                }
            }
        }
        m.placedMask = 0;
        plugin.stands().despawn(m);
        plugin.scheduler().forget(m);
        unindex(m);
        m.placed = false;
        m.status = MinionStatus.IN_ITEM;
        return true;
    }

    /**
     * Permanently deletes a minion (admin). A placed minion is removed only while its
     * complete work area is loaded, so placed blocks can be cleaned up safely.
     * Pending DROP overflow must be delivered before the record can be discarded.
     */
    public boolean delete(Minion m, boolean dropContents) {
        return delete(m, dropContents, true);
    }

    /** Internal/batch callers can defer the expensive player snapshot until the batch is complete. */
    public boolean delete(Minion m, boolean dropContents, boolean saveImmediately) {
        if (m == null || plugin.economy().hasPendingSale(m)) return false;
        World w = world(m);
        boolean wasPlaced = m.placed;
        if (wasPlaced) {
            if (w == null) return false;
            if (m.areaChunks == null) m.areaChunks = Area.chunks(m);
            if (!Area.allLoaded(w, m.areaChunks)) return false;
            if (dropContents && !m.pendingDrops.isEmpty()) {
                plugin.production().flushPendingDrops(m);
                if (!m.pendingDrops.isEmpty()) return false;
            }
        } else if (dropContents && (!m.pendingDrops.isEmpty() || !m.vault.isEmpty())) {
            // A stored minion has no safe loaded world location for its overflow or vault contents.
            return false;
        }

        Location loc = w == null ? null : new Location(w, m.x + 0.5, m.y + 0.5, m.z + 0.5);
        List<Item> spawned = new ArrayList<>();
        if (dropContents && wasPlaced && loc != null) {
            for (ItemStack stack : m.vault.snapshot()) {
                Item dropped = w.dropItemNaturally(loc, stack.clone());
                if (dropped == null || !dropped.isValid() || !stack.equals(dropped.getItemStack())) {
                    for (Item previous : spawned) {
                        if (previous.isValid()) previous.remove();
                    }
                    return false;
                }
                spawned.add(dropped);
            }
        }
        if (wasPlaced && !detach(m)) {
            for (Item previous : spawned) {
                if (previous.isValid()) previous.remove();
            }
            return false;
        }
        all.remove(m.id);
        PlayerData pd = plugin.store().get(m.owner);
        if (pd != null) {
            pd.minions.remove(m.id);
            plugin.store().markDirty(pd.uuid);
            if (saveImmediately) plugin.store().saveSoon(pd.uuid);
        }
        return true;
    }

    /** Registers a freshly created record that is not placed (admin give of a bound item). */
    public Minion createStored(PlayerData owner, TypeDef t, int tier) {
        Settings s = plugin.settings();
        Minion m = new Minion(UUID.randomUUID(), owner.uuid, t.id, s.upgradeSlots);
        m.tier = Math.max(1, Math.min(t.maxTier(), tier));
        m.radius = s.areaRadius;
        m.fullPolicy = s.defaultFullPolicy;
        m.vault = new com.minesource.sourceminions.model.Vault(plugin.bonuses().capacity(m, t));
        m.status = MinionStatus.IN_ITEM;
        m.placed = false;
        owner.minions.put(m.id, m);
        all.put(m.id, m);
        plugin.progression().discover(owner, t.id, m.tier);
        plugin.store().markDirty(owner.uuid);
        return m;
    }

    // ----------------------------------------------------------------- events
    public void onChunkLoad(World w, int cx, int cz) {
        List<Minion> list = byChunk.get(new ChunkKey(w.getUID(), cx, cz));
        if (list == null) {
            return;
        }
        for (Minion m : new ArrayList<>(list)) {
            if (m.placed && (m.x >> 4) == cx && (m.z >> 4) == cz) {
                plugin.scheduler().requestStand(m);
                plugin.production().flushPendingDrops(m);
            }
            plugin.scheduler().wake(m);
        }
    }

    public void onChunkUnload(World w, int cx, int cz) {
        List<Minion> list = byChunk.get(new ChunkKey(w.getUID(), cx, cz));
        if (list == null) {
            return;
        }
        for (Minion m : new ArrayList<>(list)) {
            if ((m.x >> 4) == cx && (m.z >> 4) == cz) {
                plugin.stands().despawn(m);
            }
            m.mobs.clear();
            plugin.scheduler().park(m, MinionStatus.UNLOADED);
            plugin.store().markDirty(m.owner);
        }
    }

    public void onJoin(Player p) {
        PlayerData pd = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
        pd.lastSeen = System.currentTimeMillis();
        for (Minion m : new ArrayList<>(pd.minions.values())) {
            if (m.placed) {
                plugin.scheduler().wake(m);
            }
        }
        if (!pd.isEmptyData()) {
            plugin.store().markDirty(pd.uuid);
        }
    }

    public void onQuit(Player p) {
        PlayerData pd = plugin.store().get(p.getUniqueId());
        if (pd == null) {
            return;
        }
        pd.lastSeen = System.currentTimeMillis();
        if (!plugin.settings().workWhileOwnerOffline) {
            for (Minion m : pd.minions.values()) {
                if (m.placed) {
                    plugin.scheduler().park(m, MinionStatus.OWNER_OFFLINE);
                }
            }
        }
        if (!pd.isEmptyData()) {
            plugin.store().saveSoon(pd.uuid);
        }
    }

    /** After /minions reload: bonuses may have changed, stands need their new look, schedule is re-evaluated. */
    public void onReload() {
        for (Minion m : all.values()) {
            m.invalidate();
            if (sanitize(m)) plugin.store().markDirty(m.owner);
            if (m.placed) {
                plugin.stands().refresh(m);
                plugin.scheduler().wake(m);
            }
        }
    }

    // ----------------------------------------------------------------- alerts
    public void notifyFull(Minion m) {
        Settings s = plugin.settings();
        PlayerData pd = plugin.store().get(m.owner);
        Player p = Bukkit.getPlayer(m.owner);
        long now = System.currentTimeMillis();
        if (p == null || pd == null || !pd.alerts || !s.alertFull || now - m.lastFullAlertAt < s.alertCooldownMs) {
            return;
        }
        TypeDef t = plugin.types().get(m.typeId);
        m.lastFullAlertAt = now;
        plugin.lang().send(p, "alert.storage-full", "type", t == null ? m.typeId : plugin.lang().typeName(plugin.lang().langOf(p), t),
                "x", String.valueOf(m.x), "y", String.valueOf(m.y), "z", String.valueOf(m.z), "world", String.valueOf(m.worldName));
    }

    public void notifyFuelOut(Minion m) {
        PlayerData pd = plugin.store().get(m.owner);
        Player p = Bukkit.getPlayer(m.owner);
        if (p == null || pd == null || !pd.alerts) {
            return;
        }
        TypeDef t = plugin.types().get(m.typeId);
        plugin.lang().send(p, "alert.fuel-out", "type", t == null ? m.typeId : plugin.lang().typeName(plugin.lang().langOf(p), t),
                "x", String.valueOf(m.x), "y", String.valueOf(m.y), "z", String.valueOf(m.z));
    }

    /** Chunk of a loaded world, convenience for listeners. */
    public boolean isOurChunk(Chunk c) {
        return byChunk.containsKey(new ChunkKey(c.getWorld().getUID(), c.getX(), c.getZ()));
    }
}
