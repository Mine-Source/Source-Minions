package com.minesource.sourceminions.listener;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.item.Keys;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.util.Area;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/** World events: chunk lifecycle, protection of the blocks minions work with, and mob drop control. */
public final class WorldListener implements Listener {

    private final SourceMinionsPlugin plugin;

    public WorldListener(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ chunks
    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent e) {
        if (plugin.isStarted()) {
            plugin.minions().onChunkLoad(e.getWorld(), e.getChunk().getX(), e.getChunk().getZ());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent e) {
        if (plugin.isStarted()) {
            plugin.minions().onChunkUnload(e.getWorld(), e.getChunk().getX(), e.getChunk().getZ());
        }
    }

    // ------------------------------------------------------------------ work blocks
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreakProtect(BlockBreakEvent e) {
        if (plugin.settings().protectWorkBlocks
                && plugin.minions().workBlockOwner(e.getBlock()) != null) {
            e.setCancelled(true);
            plugin.lang().send(e.getPlayer(), "world.work-block");
        }
    }

    // A later protection plugin may still cancel a HIGH/HIGHEST event. Only release
    // our index after all cancellable handlers have finished and the break remains allowed.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakRelease(BlockBreakEvent e) {
        Block block = e.getBlock();
        if (plugin.settings().protectWorkBlocks) {
            return;
        }
        Minion owner = plugin.minions().workBlockOwner(block);
        if (owner != null) {
            release(owner, block);
        }
    }

    private void release(Minion m, Block b) {
        int dx = b.getX() - m.x;
        int dz = b.getZ() - m.z;
        for (int idx = 0; idx < Area.spotCount(m.radius); idx++) {
            if (Area.dx(m.radius, idx) == dx && Area.dz(m.radius, idx) == dz) {
                m.placedMask &= ~(1L << idx);
                break;
            }
        }
        plugin.minions().unregisterWorkBlock(b);
        plugin.store().markDirty(m.owner);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplodeProtect(EntityExplodeEvent e) {
        protectExplosionBlocks(e.blockList());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplodeProtect(BlockExplodeEvent e) {
        protectExplosionBlocks(e.blockList());
    }

    private void protectExplosionBlocks(List<Block> blocks) {
        if (plugin.settings().protectWorkBlocks && !blocks.isEmpty()) {
            blocks.removeIf(b -> plugin.minions().workBlockOwner(b) != null);
        }
    }

    // MONITOR only observes the final affected-block list; it never mutates the event.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplodeRelease(EntityExplodeEvent e) {
        releaseExplodedWorkBlocks(e.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplodeRelease(BlockExplodeEvent e) {
        releaseExplodedWorkBlocks(e.blockList());
    }

    private void releaseExplodedWorkBlocks(List<Block> blocks) {
        if (plugin.settings().protectWorkBlocks || blocks.isEmpty()) {
            return;
        }
        for (Block block : blocks) {
            Minion owner = plugin.minions().workBlockOwner(block);
            if (owner != null) {
                release(owner, block);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (plugin.settings().protectWorkBlocks && touchesWork(e.getBlocks())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (plugin.settings().protectWorkBlocks && touchesWork(e.getBlocks())) {
            e.setCancelled(true);
        }
    }

    private boolean touchesWork(List<Block> blocks) {
        for (Block b : blocks) {
            if (plugin.minions().workBlockOwner(b) != null) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ minion mobs
    @EventHandler(priority = EventPriority.HIGH)
    public void onMobDeath(EntityDeathEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(Keys.MOB, PersistentDataType.STRING)) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }
}
