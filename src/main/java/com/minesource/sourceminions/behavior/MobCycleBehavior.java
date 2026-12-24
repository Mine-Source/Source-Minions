package com.minesource.sourceminions.behavior;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.item.Keys;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Area;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Breedable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Shared skeleton of the entity categories: spawn a stand-in mob, then "defeat" it for the drops.
 * Mobs have no AI, no gravity, are not persistent and are tracked by UUID in the minion, so no
 * entity scan is ever needed. Drops are virtual (the mob is removed, nothing falls on the ground).
 */
abstract class MobCycleBehavior implements Behavior {

    protected final SourceMinionsPlugin plugin;

    MobCycleBehavior(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Free blocks above the spot that the mob needs (2 normally, 3 for tall mobs). */
    protected int headroom(TypeDef t) {
        return switch (t.entity) {
            case ENDERMAN -> 3;
            default -> 2;
        };
    }

    /** Category specific mob set-up. */
    protected abstract void configure(Entity e, TypeDef t);

    @Override
    public Outcome act(Minion m, TypeDef t, Bonuses b, World w, long now) {
        pruneMobs(m);
        boolean full = m.mobs.size() >= t.maxMobs;
        if ((m.nextBreak || full) && !m.mobs.isEmpty()) {
            if (!plugin.production().hasRoom(m, t, b)) {
                return Outcome.STORAGE_FULL;
            }
            UUID id = m.mobs.iterator().next();
            Entity e = Bukkit.getEntity(id);
            m.mobs.remove(id);
            if (e != null) {
                e.remove();
            }
            plugin.production().harvest(m, t, b, ThreadLocalRandom.current());
            m.nextBreak = false;
            return Outcome.PRODUCED;
        }
        if (full) {
            return Outcome.ENTITY_LIMIT;
        }
        int n = Area.spotCount(m.radius);
        int start = ThreadLocalRandom.current().nextInt(n);
        for (int i = 0; i < n; i++) {
            Block spot = Area.spot(w, m, (start + i) % n);
            if (!hasSpace(spot, t)) {
                continue;
            }
            Entity e = spawn(w, spot, m, t);
            if (e == null) {
                return Outcome.ENTITY_LIMIT;
            }
            m.mobs.add(e.getUniqueId());
            m.nextBreak = true;
            return Outcome.SETUP;
        }
        return Outcome.AREA_BLOCKED;
    }

    private boolean hasSpace(Block spot, TypeDef t) {
        int h = headroom(t);
        for (int dy = 0; dy < h; dy++) {
            if (!spot.getRelative(0, dy, 0).getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    private Entity spawn(World w, Block spot, Minion m, TypeDef t) {
        try {
            Location loc = spot.getLocation().add(0.5, 0, 0.5);
            loc.setYaw(ThreadLocalRandom.current().nextFloat() * 360f);
            Entity e = w.spawnEntity(loc, t.entity);
            if (e == null || !e.isValid()) {
                if (e != null) {
                    e.remove();
                }
                return null;
            }
            e.setPersistent(false);
            e.setGravity(false);
            e.setSilent(true);
            e.setInvulnerable(true);
            e.getPersistentDataContainer().set(Keys.MOB, PersistentDataType.STRING, m.id.toString());
            if (e instanceof LivingEntity le) {
                le.setAI(false);
                le.setRemoveWhenFarAway(true);
                le.setCanPickupItems(false);
            }
            if (e instanceof Ageable a) {
                a.setAdult();
            }
            if (e instanceof Breedable br) {
                br.setBreed(false);
                br.setAgeLock(true);
            }
            configure(e, t);
            return e;
        } catch (RuntimeException ex) {
            if (plugin.settings().debug) {
                plugin.getLogger().warning("Could not spawn " + t.entity + " for minion " + m.id + ": " + ex);
            }
            return null;
        }
    }

    /** Drops tracked mobs that no longer exist (chunk unloaded, killed by something else). */
    protected void pruneMobs(Minion m) {
        Iterator<UUID> it = m.mobs.iterator();
        while (it.hasNext()) {
            Entity e = Bukkit.getEntity(it.next());
            if (e == null || !e.isValid() || e.isDead()) {
                it.remove();
            }
        }
    }

    @Override
    public boolean evaluate(Minion m, TypeDef t, World w) {
        pruneMobs(m);
        if (!m.mobs.isEmpty()) {
            m.areaOk = true;
            return true;
        }
        int n = Area.spotCount(m.radius);
        for (int idx = 0; idx < n; idx++) {
            if (hasSpace(Area.spot(w, m, idx), t)) {
                m.areaOk = true;
                return true;
            }
        }
        m.areaOk = false;
        return false;
    }

    protected void fireProof(Entity e) {
        if (e instanceof LivingEntity le) {
            le.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
        }
    }
}
