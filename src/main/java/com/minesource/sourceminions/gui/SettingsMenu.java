package com.minesource.sourceminions.gui;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.PlayerData;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Personal options: alerts, sounds, language and shared access. */
public final class SettingsMenu extends Menu {

    private final Menu back;

    public SettingsMenu(SourceMinionsPlugin plugin, Player viewer, Menu back) {
        super(plugin, viewer);
        this.back = back;
    }

    @Override
    protected String title() {
        return t("gui.settings.title");
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected void build() {
        PlayerData pd = plugin.store().getOrCreate(viewer.getUniqueId(), viewer.getName());

        set(10, Items.named(pd.alerts ? Material.LIME_DYE : Material.GRAY_DYE, t("gui.settings.alerts-name", "state", state(pd.alerts)),
                tl("gui.settings.alerts-lore")), c -> {
            click();
            pd.alerts = !pd.alerts;
            plugin.store().markDirty(pd.uuid);
            refresh();
        });
        set(11, Items.named(pd.sounds ? Material.NOTE_BLOCK : Material.BARRIER, t("gui.settings.sounds-name", "state", state(pd.sounds)),
                tl("gui.settings.sounds-lore")), c -> {
            click();
            pd.sounds = !pd.sounds;
            plugin.store().markDirty(pd.uuid);
            refresh();
        });
        List<String> langs = new ArrayList<>(plugin.lang().languages());
        java.util.Collections.sort(langs);
        set(13, Items.named(Material.WRITABLE_BOOK, t("gui.settings.lang-name", "lang", lang), tl("gui.settings.lang-lore", "langs", String.join(", ", langs))), c -> {
            click();
            int i = langs.indexOf(lang);
            pd.lang = langs.get((i + 1) % langs.size());
            plugin.store().markDirty(pd.uuid);
            refresh();
        });
        if (plugin.settings().sharingEnabled) {
            set(15, Items.named(Material.PLAYER_HEAD, t("gui.settings.trusted-name", "n", String.valueOf(pd.trusted.size())),
                    tl("gui.settings.trusted-lore")), c -> {
                click();
                new TrustedMenu(plugin, viewer, this).open();
            });
        }
        if (back != null) {
            backButton(18, back);
        }
        fillEmpty();
    }

    private String state(boolean on) {
        return t(on ? "common.on" : "common.off");
    }
}
