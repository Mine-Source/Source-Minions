package com.minesource.sourceminions.qa;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.model.Minion;
import org.bukkit.Bukkit;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.java.JavaPlugin;

public final class SpigotQaPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        var command = getCommand("spigotqa");
        if (command == null) {
            getLogger().severe("Missing spigotqa command descriptor; disabling helper.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        command.setExecutor((sender, cmd, label, args) -> {
            if (args.length != 1 || !"visual".equalsIgnoreCase(args[0])) {
                sender.sendMessage("Usage: /spigotqa visual");
                return true;
            }
            try {
                SourceMinionsPlugin source = (SourceMinionsPlugin)
                        Bukkit.getPluginManager().getPlugin("SourceMinions");
                if (source == null || !source.isStarted()) {
                    throw new IllegalStateException("SourceMinions is not ready");
                }
                Minion minion = source.minions().all().stream()
                        .filter(candidate -> candidate.placed)
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("No placed minion found"));
                source.stands().refresh(minion);
                Entity entity = minion.standId == null ? null : Bukkit.getEntity(minion.standId);
                if (!(entity instanceof ArmorStand stand) || !stand.isValid()) {
                    throw new IllegalStateException("Placed minion has no valid ArmorStand");
                }
                boolean expected = source.settings().standSmall;
                if (stand.isSmall() != expected) {
                    throw new IllegalStateException("Expected small=" + expected + " but got " + stand.isSmall());
                }
                getLogger().info("SPIGOT_QA_VISUAL_SIZE_PASS small=" + stand.isSmall());
                sender.sendMessage("Spigot minion visual check passed.");
            } catch (Throwable error) {
                getLogger().severe("SPIGOT_QA_FAIL " + error);
                error.printStackTrace();
                sender.sendMessage("Spigot minion visual check failed: " + error.getMessage());
            }
            return true;
        });
        getLogger().info("SourceMinions Spigot QA helper enabled.");
    }
}
