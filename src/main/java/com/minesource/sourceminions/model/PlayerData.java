package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything stored for one player: minions, collection, depot, settings. One file per player. */
public final class PlayerData {

    public final UUID uuid;
    public String name;
    public String lang;                       // null = server default
    public final Map<UUID, Minion> minions = new LinkedHashMap<>();
    public final Set<String> discovered = new LinkedHashSet<>();   // "type:tier"
    public final Set<UUID> trusted = new LinkedHashSet<>();
    public Vault depot;
    public boolean alerts = true;
    public boolean sounds = true;
    public int bonusSlots;
    public long totalProduced;
    public final Map<Material, Long> produced = new EnumMap<>(Material.class);
    public long createdAt = System.currentTimeMillis();
    public long lastSeen = System.currentTimeMillis();

    public PlayerData(UUID uuid, String name, int depotSlots) {
        this.uuid = uuid;
        this.name = name;
        this.depot = new Vault(depotSlots);
    }

    public int placedCount() {
        int c = 0;
        for (Minion m : minions.values()) {
            if (m.placed) {
                c++;
            }
        }
        return c;
    }

    public boolean isEmptyData() {
        return minions.isEmpty() && discovered.isEmpty() && trusted.isEmpty() && depot.isEmpty()
                && bonusSlots == 0 && lang == null;
    }
}
