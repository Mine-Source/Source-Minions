package com.minesource.sourceminions.manager;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.item.Keys;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/**
 * Visual body of a minion: one non-persistent armor stand per placed minion, created only while
 * its chunk is loaded. Because it is not persistent it can never be saved into the world, so there
 * are no orphan entities after crashes; it is simply re-created when the chunk loads again.
 */
public final class StandManager {

    private final SourceMinionsPlugin plugin;

    public StandManager(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Minion represented by an entity, or null if it is not one of our stands. */
    public Minion minionOf(Entity e) {
        if (!(e instanceof ArmorStand)) {
            return null;
        }
        String id = e.getPersistentDataContainer().get(Keys.STAND, PersistentDataType.STRING);
        if (id == null) {
            return null;
        }
        try {
            return plugin.minions().get(UUID.fromString(id));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public boolean isOurStand(Entity e) {
        return e instanceof ArmorStand && e.getPersistentDataContainer().has(Keys.STAND, PersistentDataType.STRING);
    }

    public void spawn(Minion m) {
        if (!m.placed) {
            return;
        }
        TypeDef t = plugin.types().get(m.typeId);
        World w = plugin.minions().world(m);
        if (t == null || w == null || !w.isChunkLoaded(m.x >> 4, m.z >> 4)) {
            return;
        }
        if (m.standId != null) {
            Entity existing = Bukkit.getEntity(m.standId);
            if (existing != null && existing.isValid()) {
                return;
            }
            m.standId = null;
        }
        Location loc = new Location(w, m.x + 0.5, m.y, m.z + 0.5, m.yaw, 0f);
        // adopt a stand that survived a plugin reload instead of creating a duplicate
        for (Entity near : w.getNearbyEntities(loc, 0.8, 1.2, 0.8)) {
            if (isOurStand(near)) {
                Minion owner = minionOf(near);
                if (owner == m && m.standId == null) {
                    m.standId = near.getUniqueId();
                    apply((ArmorStand) near, m, t);
                } else {
                    near.remove();
                }
            }
        }
        if (m.standId != null) {
            return;
        }
        ArmorStand st = w.spawn(loc, ArmorStand.class, as -> {
            as.setPersistent(false);
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setArms(true);
            as.setBasePlate(false);
            as.setSilent(true);
            as.setCanPickupItems(false);
            as.setCollidable(false);
            apply(as, m, t);
        });
        m.standId = st.getUniqueId();
    }

    /** (Re)applies name and equipment. */
    private void apply(ArmorStand as, Minion m, TypeDef t) {
        // Apply on spawn, reload refresh, and adoption of an existing stand.
        as.setSmall(plugin.settings().standSmall);
        as.getPersistentDataContainer().set(Keys.STAND, PersistentDataType.STRING, m.id.toString());
        String lang = plugin.lang().defaultLang();
        if (plugin.settings().standShowName) {
            as.setCustomName(plugin.lang().tr(lang, "stand.name", "type", plugin.lang().typeName(lang, t),
                    "tier", String.valueOf(m.tier)));
            as.setCustomNameVisible(true);
        } else {
            as.setCustomNameVisible(false);
        }
        EntityEquipment eq = as.getEquipment();
        if (eq == null) {
            return;
        }
        eq.setHelmet(new ItemStack(t.icon));
        eq.setChestplate(leather(Material.LEATHER_CHESTPLATE, t));
        eq.setLeggings(leather(Material.LEATHER_LEGGINGS, t));
        eq.setBoots(leather(Material.LEATHER_BOOTS, t));
        eq.setItemInMainHand(new ItemStack(t.tool));
    }

    private ItemStack leather(Material mat, TypeDef t) {
        ItemStack it = new ItemStack(mat);
        LeatherArmorMeta meta = (LeatherArmorMeta) it.getItemMeta();
        if (meta != null) {
            meta.setColor(t.color);
            it.setItemMeta(meta);
        }
        return it;
    }

    public void refresh(Minion m) {
        if (m.standId == null) {
            return;
        }
        Entity e = Bukkit.getEntity(m.standId);
        TypeDef t = plugin.types().get(m.typeId);
        if (e instanceof ArmorStand as && t != null && as.isValid()) {
            apply(as, m, t);
        }
    }

    public void despawn(Minion m) {
        if (m.standId != null) {
            Entity e = Bukkit.getEntity(m.standId);
            if (e != null) {
                e.remove();
            }
            m.standId = null;
        }
        for (UUID mobId : m.mobs) {
            Entity mob = Bukkit.getEntity(mobId);
            if (mob != null) {
                mob.remove();
            }
        }
        m.mobs.clear();
    }

    public void despawnAll() {
        for (Minion m : plugin.minions().all()) {
            despawn(m);
        }
    }
}
