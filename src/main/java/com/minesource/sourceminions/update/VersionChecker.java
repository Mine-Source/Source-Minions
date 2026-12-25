package com.minesource.sourceminions.update;

import com.minesource.sourceminions.SourceMinionsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.scheduler.BukkitTask;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks GitHub Releases away from the server thread. It only reports availability:
 * it never downloads, replaces or restarts the plugin.
 */
public final class VersionChecker {

    private static final String RELEASE_API =
            "https://api.github.com/repos/Mine-Source/Source-Minions/releases/latest";
    private static final Pattern TAG = Pattern.compile(
            "\\\"tag_name\\\"\\s*:\\s*\\\"v?([0-9]+\\.[0-9]+\\.[0-9]+)\\\"");
    private static final Pattern VERSION = Pattern.compile(
            "^[vV]?(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)"
                    + "(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?$");
    private static final long CHECK_PERIOD_TICKS = 6L * 60L * 60L * 20L;
    private static final int TIMEOUT_MILLIS = 3500;
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;

    private final SourceMinionsPlugin plugin;
    private final String currentVersion;
    private final AtomicBoolean requestInProgress = new AtomicBoolean();
    private BukkitTask task;
    private volatile String latestVersion;
    private volatile boolean checked;
    private volatile boolean stopped;
    private String lastNotifiedVersion;

    public VersionChecker(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
        this.currentVersion = plugin.getDescription().getVersion();
    }

    public synchronized void start() {
        if (task != null || stopped || !plugin.getConfig().getBoolean("updates.enabled", true)) {
            return;
        }
        try {
            task = Bukkit.getScheduler().runTaskTimerAsynchronously(
                    plugin, this::check, 20L, CHECK_PERIOD_TICKS);
        } catch (IllegalPluginAccessException ignored) {
            stopped = true;
        }
    }

    public synchronized void stop() {
        stopped = true;
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void check() {
        if (stopped || !plugin.isEnabled() || !requestInProgress.compareAndSet(false, true)) {
            return;
        }

        try {
            String found = fetchLatestVersion();
            if (found == null || stopped || !plugin.isEnabled()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (stopped || !plugin.isEnabled()) {
                    return;
                }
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
        } finally {
            requestInProgress.set(false);
        }
    }

    public void notifyIfAvailable(Player player) {
        if (player != null && player.isOnline()
                && player.hasPermission("sourceminions.admin") && isUpdateAvailable()) {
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
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "SourceMinions-UpdateChecker");

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }

            byte[] response;
            try (InputStream stream = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int total = 0;
                int read;
                while ((read = stream.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_RESPONSE_BYTES) {
                        return null;
                    }
                    output.write(buffer, 0, read);
                }
                response = output.toByteArray();
            }

            Matcher matcher = TAG.matcher(new String(response, StandardCharsets.UTF_8));
            return matcher.find() ? matcher.group(1) : null;
        } catch (Exception ignored) {
            // Offline servers, rate limits, malformed responses and TLS failures are non-fatal.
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
        Version a = Version.parse(left);
        Version b = Version.parse(right);
        if (a == null || b == null) {
            return 0;
        }

        int compared = a.major.compareTo(b.major);
        if (compared == 0) compared = a.minor.compareTo(b.minor);
        if (compared == 0) compared = a.patch.compareTo(b.patch);
        if (compared != 0) {
            return compared;
        }
        if (a.prerelease == null) return b.prerelease == null ? 0 : 1;
        if (b.prerelease == null) return -1;
        return comparePrerelease(a.prerelease, b.prerelease);
    }

    private static int comparePrerelease(String left, String right) {
        String[] a = left.split("\\.", -1);
        String[] b = right.split("\\.", -1);
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            boolean aNumeric = a[i].matches("[0-9]+");
            boolean bNumeric = b[i].matches("[0-9]+");
            int compared;
            if (aNumeric && bNumeric) {
                compared = new BigInteger(a[i]).compareTo(new BigInteger(b[i]));
            } else if (aNumeric != bNumeric) {
                compared = aNumeric ? -1 : 1;
            } else {
                compared = a[i].compareTo(b[i]);
            }
            if (compared != 0) {
                return compared;
            }
        }
        return Integer.compare(a.length, b.length);
    }

    private static final class Version {
        private final BigInteger major;
        private final BigInteger minor;
        private final BigInteger patch;
        private final String prerelease;

        private Version(BigInteger major, BigInteger minor, BigInteger patch, String prerelease) {
            this.major = major;
            this.minor = minor;
            this.patch = patch;
            this.prerelease = prerelease;
        }

        private static Version parse(String value) {
            if (value == null) {
                return null;
            }
            Matcher matcher = VERSION.matcher(value.trim());
            if (!matcher.matches()) {
                return null;
            }
            String prerelease = matcher.group(4);
            if (prerelease != null) {
                for (String identifier : prerelease.split("\\.", -1)) {
                    if (identifier.isEmpty()
                            || (identifier.length() > 1 && identifier.startsWith("0")
                            && identifier.matches("[0-9]+"))) {
                        return null;
                    }
                }
            }
            return new Version(new BigInteger(matcher.group(1)),
                    new BigInteger(matcher.group(2)), new BigInteger(matcher.group(3)), prerelease);
        }
    }
}
