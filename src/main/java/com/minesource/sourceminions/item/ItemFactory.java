package com.minesource.sourceminions.item;

import com.minesource.sourceminions.config.Lang;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.Effects;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.StorageDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;
import com.minesource.sourceminions.util.Text;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Creates and validates every special item. Identity lives in signed PDC, never in name or lore. */
public final class ItemFactory {

    public enum Kind { MINION, FUEL, UPGRADE, STORAGE }

    /** Verified contents of a special item. uid is null for unbound (freshly crafted) minions. */
    public record Info(Kind kind, String id, int tier, UUID uid, int rev) {
    }

    private final Supplier<Lang> lang;
    private final Supplier<Settings> settings;
    private final Signer signer;

    public ItemFactory(Supplier<Lang> lang, Supplier<Settings> settings, Signer signer) {
        this.lang = lang;
        this.settings = settings;
        this.signer = signer;
    }

    private static String payload(Kind k, String id, int tier, UUID uid, int rev) {
        return k.name() + "|" + id + "|" + tier + "|" + (uid == null ? "-" : uid) + "|" + rev;
    }

    private void tag(ItemMeta meta, Kind k, String id, int tier, UUID uid, int rev) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(Keys.KIND, PersistentDataType.STRING, k.name());
        pdc.set(Keys.ID, PersistentDataType.STRING, id);
        pdc.set(Keys.TIER, PersistentDataType.INTEGER, tier);
        pdc.set(Keys.REV, PersistentDataType.INTEGER, rev);
        if (uid != null) {
            pdc.set(Keys.UID, PersistentDataType.STRING, uid.toString());
        }
        pdc.set(Keys.SIG, PersistentDataType.STRING, signer.sign(payload(k, id, tier, uid, rev)));
    }

    /** Minion item. uid == null: a fresh, unbound minion (from crafting / admin give). */
    public ItemStack minion(TypeDef t, int tier, UUID uid, int rev) {
        String l = lang.get().defaultLang();
        ItemStack it = new ItemStack(t.icon);
        ItemMeta meta = it.getItemMeta();
        String tname = lang.get().typeName(l, t);
        meta.setDisplayName(lang.get().tr(l, "item.minion.name", "type", tname, "tier", String.valueOf(tier)));
        List<String> lore = new ArrayList<>(lang.get().list(l, "item.minion.lore", "type", tname, "tier", String.valueOf(tier),
                "category", lang.get().tr(l, "category." + t.category.name())));
        lore.addAll(lang.get().list(l, uid == null ? "item.minion.fresh" : "item.minion.bound"));
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        meta.setEnchantmentGlintOverride(true);
        tag(meta, Kind.MINION, t.id, tier, uid, rev);
        it.setItemMeta(meta);
        return it;
    }

    public ItemStack fuel(FuelDef f) {
        String l = lang.get().defaultLang();
        ItemStack it = new ItemStack(f.material());
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(lang.get().itemName(l, "fuel", f.id(), f.name()));
        List<String> lore = new ArrayList<>(lang.get().list(l, "item.fuel.lore", "duration",
                f.permanent() ? lang.get().tr(l, "common.permanent") : Text.duration(f.durationMs())));
        lore.addAll(effectLines(l, f.effects()));
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        meta.setEnchantmentGlintOverride(true);
        tag(meta, Kind.FUEL, f.id(), 0, null, 0);
        it.setItemMeta(meta);
        return it;
    }

    public ItemStack upgrade(UpgradeDef u) {
        String l = lang.get().defaultLang();
        ItemStack it = new ItemStack(u.material());
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(lang.get().itemName(l, "upgrade", u.id(), u.name()));
        List<String> lore = new ArrayList<>(lang.get().list(l, "item.upgrade.lore"));
        lore.addAll(effectLines(l, u.effects()));
        if (u.minTier() > 1) {
            lore.add(lang.get().tr(l, "item.upgrade.min-tier", "tier", String.valueOf(u.minTier())));
        }
        String cats = u.categories().isEmpty() ? lang.get().tr(l, "common.all")
                : String.join(", ", u.categories().stream().map(c -> lang.get().tr(l, "category." + c.name())).toList());
        lore.add(lang.get().tr(l, "item.upgrade.categories", "categories", cats));
        if (!u.types().isEmpty()) {
            lore.add(lang.get().tr(l, "item.upgrade.types", "types", String.join(", ", u.types())));
        }
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        meta.setEnchantmentGlintOverride(true);
        tag(meta, Kind.UPGRADE, u.id(), 0, null, 0);
        it.setItemMeta(meta);
        return it;
    }

    public ItemStack storage(StorageDef s) {
        String l = lang.get().defaultLang();
        ItemStack it = new ItemStack(s.material());
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(lang.get().itemName(l, "storage", s.id(), s.name()));
        meta.setLore(lang.get().list(l, "item.storage.lore", "slots", String.valueOf(s.slots())));
        meta.addItemFlags(ItemFlag.values());
        meta.setEnchantmentGlintOverride(true);
        tag(meta, Kind.STORAGE, s.id(), 0, null, 0);
        it.setItemMeta(meta);
        return it;
    }

    /** Reads and VERIFIES a special item. Returns null for anything that is not an authentic plugin item. */
    public Info read(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer pdc = it.getItemMeta().getPersistentDataContainer();
        String kind = pdc.get(Keys.KIND, PersistentDataType.STRING);
        String id = pdc.get(Keys.ID, PersistentDataType.STRING);
        Integer tier = pdc.get(Keys.TIER, PersistentDataType.INTEGER);
        Integer rev = pdc.get(Keys.REV, PersistentDataType.INTEGER);
        String sig = pdc.get(Keys.SIG, PersistentDataType.STRING);
        if (kind == null || id == null || tier == null || rev == null || sig == null) {
            return null;
        }
        Kind k;
        try {
            k = Kind.valueOf(kind);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        UUID uid = null;
        String us = pdc.get(Keys.UID, PersistentDataType.STRING);
        if (us != null) {
            try {
                uid = UUID.fromString(us);
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        if (!signer.verify(payload(k, id, tier, uid, rev), sig)) {
            return null;
        }
        return new Info(k, id, tier, uid, rev);
    }

    public Info read(ItemStack it, Kind expected) {
        Info i = read(it);
        return i != null && i.kind() == expected ? i : null;
    }

    /** Human readable lines for an Effects bundle (only non-neutral effects). */
    public List<String> effectLines(String l, Effects e) {
        Lang lg = lang.get();
        List<String> out = new ArrayList<>();
        if (e.speed() != 0) {
            out.add(lg.tr(l, "effect.speed", "v", Text.signedPct(e.speed())));
        }
        if (e.outputChance() != 0) {
            out.add(lg.tr(l, "effect.output", "v", Text.signedPct(e.outputChance())));
        }
        if (e.storageSlots() != 0) {
            out.add(lg.tr(l, "effect.storage", "v", (e.storageSlots() > 0 ? "+" : "") + e.storageSlots()));
        }
        if (e.fuelSaving() != 0) {
            out.add(lg.tr(l, "effect.fuel-saving", "v", Text.signedPct(e.fuelSaving())));
        }
        if (e.xp() != 0) {
            out.add(lg.tr(l, "effect.xp", "v", Text.signedPct(e.xp())));
        }
        if (e.wasteReduction() != 0) {
            out.add(lg.tr(l, "effect.waste", "v", Text.signedPct(e.wasteReduction())));
        }
        if (e.autoSmelt()) {
            out.add(lg.tr(l, "effect.auto-smelt"));
        }
        if (e.compact()) {
            out.add(lg.tr(l, "effect.compact"));
        }
        if (e.autoDeposit()) {
            out.add(lg.tr(l, "effect.auto-deposit"));
        }
        if (e.rareMult() != 1.0) {
            out.add(lg.tr(l, "effect.rare", "v", "x" + Text.dec(e.rareMult())));
        }
        return out;
    }

    /** True when the item carries any plugin tag, valid or forged. Used to keep such items out of vanilla mechanics. */
    public boolean isSpecial(ItemStack it) {
        return it != null && !it.getType().isAir() && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(Keys.KIND, PersistentDataType.STRING);
    }
}
