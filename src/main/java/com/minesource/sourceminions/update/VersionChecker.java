package com.minesource.sourceminions.update;

import com.minesource.sourceminions.SourceMinionsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks GitHub Releases away from the server thread. It only reports availability:
 * it never downloads, replaces or restarts the plugin.
 */
public final class VersionChecker {

    private static final String RELEASE_API =
            "https://api.github.com/repos/Mine-Source/Source-Minions/releases/latest";
    private static final Pattern TAG = Pattern.compile("\\\"tag_name\\\"\\s*:\\s*\\\"v?([0-9]+\\.[0-9]+\\.[0-9]+)\\\"");
    private static final long CHECK_PERIOD_TICKS = 6L * 60L * 60L * 20L;
    private static final int TIMEOUT_MILLIS = 3500;

    private final SourceMinionsPlugin plugin;
    private final String currentVersion;
    private BukkitTask task;
    private volatile String latestVersion;
    private volatile boolean checked;
    private String lastNotifiedVersion;

    public VersionChecker(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
        this.currentVersion = plugin.getDescription().getVersion();
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("updates.enabled", true)) {
            plugin.getLogger().info("Update checks are disabled in config.yml.");
            return;
        }
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin, this::check, 20L, CHECK_PERIOD_TICKS);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void check() {
        String found = fetchLatestVersion();
        if (found == null) {
            return; // Network/API failures are intentionally silent.
        }
        if (!plugin.isEnabled()) {
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
            latestVersion = found;
            checked = true;
            if (isUpdateAvailable() && !found.equals(lastNotifiedVersion)) {
                lastNotifiedVersion = found;
                for (Player player : Bukkit.getOnlinePlayers()) {
                    notifyIfAvailable(player);
                }
                plugin.getLogger().info("A newer stable SourceMinions release is available: "
                        + found + " (current: " + currentVersion + ").");
            }
            });
        } catch (IllegalPluginAccessException ignored) {
            // The plugin may be shutting down while the asynchronous request finishes.
        }
    }

    public void notifyIfAvailable(Player player) {
        if (player != null && player.hasPermission("sourceminions.admin") && isUpdateAvailable()) {
            plugin.lang().send(player, "cmd.update-available",
                    "current", currentVersion, "latest", latestVersion);
        }
    }

    private String fetchLatestVersion() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(RELEASE_API).toURL().openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "SourceMinions-UpdateChecker");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                return null;
            }
            StringBuilder body = new StringBuilder();
            try (InputStream stream = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && body.length() < 65536) {
                    body.append(line);
                }
            }
            Matcher matcher = TAG.matcher(body);
            return matcher.find() ? matcher.group(1) : null;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public boolean hasChecked() {
        return checked;
    }

    public String latestVersion() {
        return latestVersion;
    }

    public boolean isUpdateAvailable() {
        String latest = latestVersion;
        return latest != null && compareVersions(latest, currentVersion) > 0;
    }

    private static int compareVersions(String left, String right) {
        String[] a = left.split("\\.");
        String[] b = right.split("\\.");
        for (int i = 0; i < 3; i++) {
            int av = i < a.length ? Integer.parseInt(a[i]) : 0;
            int bv = i < b.length ? Integer.parseInt(b[i]) : 0;
            int compared = Integer.compare(av, bv);
            if (compared != 0) {
                return compared;
            }
        }
        return 0;
    }
}
