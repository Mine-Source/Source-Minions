package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.util.Items;
import com.minesource.sourceminions.util.Text;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Small helpers shared by the menus. */
final class MenuUtil {

    private MenuUtil() {
    }

    static Material statusMaterial(MinionStatus s) {
        return switch (s) {
            case WORKING -> Material.LIME_CONCRETE;
            case NEW -> Material.LIGHT_BLUE_CONCRETE;
            case PAUSED -> Material.GRAY_CONCRETE;
            case STORAGE_FULL -> Material.RED_CONCRETE;
            case AREA_BLOCKED, MISSING_REQUIREMENT, ENTITY_LIMIT -> Material.ORANGE_CONCRETE;
            case OWNER_OFFLINE, UNLOADED -> Material.BLUE_CONCRETE;
            case THROTTLED -> Material.YELLOW_CONCRETE;
            case IN_ITEM -> Material.WHITE_CONCRETE;
        };
    }

    static String date(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(ms));
    }

    /** Copies an item adding lore lines after the existing ones. */
    static ItemStack withLore(ItemStack base, List<String> extra) {
        ItemStack it = base.clone();
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            List<String> lore = meta.getLore() == null ? new ArrayList<>() : new ArrayList<>(meta.getLore());
            lore.addAll(extra);
            meta.setLore(lore);
            it.setItemMeta(meta);
        }
        return it;
    }

    static String typeName(SourceMinionsPlugin plugin, String lang, Minion m) {
        TypeDef t = plugin.types().get(m.typeId);
        return t == null ? m.typeId : plugin.lang().typeName(lang, t);
    }

    static String xpBar(SourceMinionsPlugin plugin, long xp) {
        long[] pr = plugin.progression().progress(xp);
        if (pr[1] <= 0) {
            return "&a&lMAX";
        }
        return Text.bar((double) pr[0] / pr[1], 20, "&a", "&8") + " &7" + Text.num(pr[0]) + "/" + Text.num(pr[1]);
    }

    static ItemStack filler() {
        return Items.named(Material.GRAY_STAINED_GLASS_PANE, " ");
    }
}
