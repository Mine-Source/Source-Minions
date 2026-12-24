package com.minesource.sourceminions.listener;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.gui.MinionMenu;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.manager.MinionManager.Access;
import com.minesource.sourceminions.manager.MinionManager.PlaceResult;
import com.minesource.sourceminions.manager.MinionOps.Result;
import com.minesource.sourceminions.model.Destination;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.util.Blocks;
import com.minesource.sourceminions.util.Text;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Player interaction: placing minions, opening their menu, linking containers and protecting the stands. */
public final class MinionListener implements Listener {

    private final SourceMinionsPlugin plugin;

    public MinionListener(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ placing / linking
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) {
            return;
        }
        Player p = e.getPlayer();
        if (!plugin.isStarted()) {
            return;
        }
        Block clicked = e.getClickedBlock();

        // container linking has priority over everything else
        if (plugin.menus().linkingMinion(p) != null) {
            e.setCancelled(true);
            link(p, clicked);
            return;
        }

        ItemStack hand = e.getItem();
        if (hand == null || !plugin.itemFactory().isSpecial(hand)) {
            return;
        }
        ItemFactory.Info info = plugin.itemFactory().read(hand);
        if (info == null || info.kind() != ItemFactory.Kind.MINION) {
            e.setCancelled(true);       // fuels, upgrades, storages (or forged items) never act on the world
            return;
        }
        if (e.useItemInHand() == Event.Result.DENY) {
            return;
        }
        if (clicked.getType().isInteractable() && !p.isSneaking()) {
            return;                     // the player meant to use the block
        }
        e.setCancelled(true);
        Block target = Blocks.replaceable(clicked) ? clicked : clicked.getRelative(e.getBlockFace());
        PlaceResult r = plugin.minions().place(p, info, target.getLocation());
        PlayerData pd = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
        plugin.lang().send(p, "place." + r.name(),
                "limit", String.valueOf(plugin.progression().slotLimit(pd, p)),
                "max", String.valueOf(plugin.settings().maxPerChunk));
        if (r == PlaceResult.OK) {
            hand.setAmount(hand.getAmount() - 1);   // consumed on every game mode, so nothing can be copied
        }
    }

    private void link(Player p, Block clicked) {
        var id = plugin.menus().linkingMinion(p);
        plugin.menus().stopLinking(p);
        Minion m = id == null ? null : plugin.minions().get(id);
        if (m == null || !m.placed || !plugin.minions().can(p, m, Access.UPGRADE)) {
            plugin.lang().send(p, "ops.NO_ACCESS");
            return;
        }
        if (!plugin.settings().allowContainers || !(clicked.getState() instanceof Container)
                || !clicked.getWorld().getUID().equals(m.worldId)) {
            plugin.lang().send(p, "gui.logistics.link-invalid");
            return;
        }
        double dist = Math.sqrt(Math.pow(clicked.getX() - m.x, 2) + Math.pow(clicked.getY() - m.y, 2) + Math.pow(clicked.getZ() - m.z, 2));
        if (dist > plugin.settings().containerRadius) {
            plugin.lang().send(p, "gui.logistics.link-far", "radius", String.valueOf(plugin.settings().containerRadius));
            return;
        }
        Destination d = m.dest;
        d.type = Destination.Type.CONTAINER;
        d.containerWorld = clicked.getWorld().getUID();
        d.cx = clicked.getX();
        d.cy = clicked.getY();
        d.cz = clicked.getZ();
        plugin.store().markDirty(m.owner);
        plugin.lang().send(p, "gui.logistics.linked", "x", String.valueOf(d.cx), "y", String.valueOf(d.cy), "z", String.valueOf(d.cz));
        new com.minesource.sourceminions.gui.LogisticsMenu(plugin, p, m, new MinionMenu(plugin, p, m, null)).open();
    }

    /** Special items must never become vanilla blocks (storage items are chests, for example). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (plugin.itemFactory().isSpecial(e.getItemInHand())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (plugin.itemFactory().isSpecial(e.getItem())) {
            e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ stand interaction
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStandClick(PlayerInteractAtEntityEvent e) {
        Minion m = plugin.stands().minionOf(e.getRightClicked());
        if (m == null) {
            return;
        }
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || !plugin.isStarted()) {
            return;
        }
        Player p = e.getPlayer();
        if (!p.hasPermission("sourceminions.use")) {
            plugin.lang().send(p, "cmd.no-permission");
            return;
        }
        if (!plugin.minions().can(p, m, Access.VIEW)) {
            plugin.lang().send(p, "ops.NO_ACCESS");
            return;
        }
        if (p.isSneaking()) {
            int[] moved = new int[1];
            Result r = plugin.ops().collectAll(p, m, moved);
            if (r == Result.OK) {
                plugin.lang().send(p, "gui.collect.done", "n", Text.num(moved[0]));
            } else {
                plugin.lang().send(p, "ops." + r.name());
            }
            return;
        }
        new MinionMenu(plugin, p, m, null).open();
    }

    /** The plain entity interaction (name tags, leads, armor swaps...) is blocked for our stands. */
    @EventHandler(priority = EventPriority.LOW)
    public void onStandEntityInteract(PlayerInteractEntityEvent e) {
        if (plugin.stands().isOurStand(e.getRightClicked())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onManipulate(PlayerArmorStandManipulateEvent e) {
        if (plugin.stands().isOurStand(e.getRightClicked())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onStandDamage(EntityDamageEvent e) {
        Entity en = e.getEntity();
        if (plugin.stands().isOurStand(en)) {
            e.setCancelled(true);
        }
    }
}
