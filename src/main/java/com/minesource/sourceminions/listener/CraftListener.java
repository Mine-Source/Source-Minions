package com.minesource.sourceminions.listener;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.model.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;

/** Crafting rules: permission to craft, special items are never ingredients, crafting discovers types. */
public final class CraftListener implements Listener {

    private final SourceMinionsPlugin plugin;

    public CraftListener(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent e) {
        if (e.getInventory().getResult() == null) {
            return;
        }
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (plugin.itemFactory().isSpecial(it)) {
                e.getInventory().setResult(null);   // plugin items are not ingredients of anything
                return;
            }
        }
        if (plugin.itemFactory().read(e.getInventory().getResult()) != null
                && e.getView().getPlayer() instanceof Player p && !p.hasPermission("sourceminions.craft")) {
            e.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        ItemStack result = e.getRecipe().getResult();
        ItemFactory.Info info = plugin.itemFactory().read(result);
        if (info == null) {
            return;
        }
        if (!p.hasPermission("sourceminions.craft")) {
            e.setCancelled(true);
            return;
        }
        if (info.kind() == ItemFactory.Kind.MINION) {
            PlayerData pd = plugin.store().getOrCreate(p.getUniqueId(), p.getName());
            if (plugin.progression().discover(pd, info.id(), info.tier())) {
                plugin.lang().send(p, "craft.discovered");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent e) {
        for (ItemStack it : e.getInventory().getContents()) {
            if (plugin.itemFactory().isSpecial(it)) {
                e.setResult(null);
                return;
            }
        }
    }
}
