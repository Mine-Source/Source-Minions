package com.minesource.sourceminions.storage;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Persistence: one YAML file per player under data/players.
 *  - Reads: file bytes are read on the IO thread, parsing is budgeted on the main thread.
 *  - Writes: the YAML string is built on the main thread (budgeted per tick), written on the IO thread
 *    to a temp file and moved atomically over the target. The previous file is kept as .bak.
 *  - Writes are batched: dirty players are flushed at most every saving.autosave-seconds.
 *  - A corrupt file falls back to its .bak; if that fails too it is quarantined, other files are untouched.
 */
public final class DataStore {

    private record Raw(UUID uuid, String main, String bak) {
    }

    private final SourceMinionsPlugin plugin;
    private final Path dir;
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Set<UUID> dirty = new LinkedHashSet<>();
    // A recovered .bak is already the known-good backup; never replace it with the corrupt main file.
    private final Set<UUID> recoveredFromBackup = ConcurrentHashMap.newKeySet();
    private final ArrayDeque<UUID> pendingSave = new ArrayDeque<>();
    private final ExecutorService io;
    private BukkitTask saveTask;
    private BukkitTask loadTask;
    private long lastBatch = System.currentTimeMillis();
    private volatile boolean ready;
    private boolean incompatiblePlayerData;

    // metrics
    private volatile long filesWritten;
    private volatile long lastWriteMs;

    public DataStore(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
        this.dir = plugin.getDataFolder().toPath().resolve("data").resolve("players");
        this.io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "SourceMinions-IO");
            t.setDaemon(false);
            return t;
        });
    }

    public boolean ready() {
        return ready;
    }

    public PlayerData get(UUID id) {
        return id == null ? null : players.get(id);
    }

    public PlayerData getOrCreate(UUID id, String name) {
        PlayerData pd = players.get(id);
        if (pd == null) {
            pd = new PlayerData(id, name, plugin.settings().depotSlots);
            players.put(id, pd);
        } else if (name != null && !name.equals(pd.name)) {
            pd.name = name;
            markDirty(id);
        }
        return pd;
    }

    public Collection<PlayerData> all() {
        return players.values();
    }

    public void markDirty(UUID id) {
        if (id != null) {
            dirty.add(id);
        }
    }

    public int dirtyCount() {
        return dirty.size() + pendingSave.size();
    }

    public long filesWritten() {
        return filesWritten;
    }

    // ---------------------------------------------------------------- loading

    /** Reads every player file; parsing is spread over several ticks. onDone runs on the main thread. */
    public void loadAll(Runnable onDone) {
        try {
            Files.createDirectories(dir);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Cannot create data folder", ex);
        }
        ArrayDeque<Raw> queue = new ArrayDeque<>();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<Raw> raws = new ArrayList<>();
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    String n = f.getFileName().toString();
                    if (!n.endsWith(".yml")) {
                        continue;
                    }
                    try {
                        UUID id = UUID.fromString(n.substring(0, n.length() - 4));
                        String main = readQuiet(f);
                        String bak = readQuiet(dir.resolve(id + ".bak"));
                        raws.add(new Raw(id, main, bak));
                    } catch (IllegalArgumentException ignored) {
                        // not a player file
                    }
                }
            } catch (IOException | SecurityException ex) {
                plugin.getLogger().log(Level.SEVERE,
                        "Cannot list player files. Refusing startup to avoid running with an empty player store.", ex);
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getPluginManager().disablePlugin(plugin));
                } catch (IllegalStateException | org.bukkit.plugin.IllegalPluginAccessException late) {
                    plugin.getLogger().severe("Could not disable SourceMinions after a player-data directory read failure.");
                }
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                queue.addAll(raws);
                startParsing(queue, onDone, raws.size());
            });
        });
    }

    private static String readQuiet(Path p) throws IOException {
        // Distinguish a genuinely absent backup from an unreadable file. Treating an IO
        // failure as "missing" could quarantine a valid player file after a transient error.
        if (Files.notExists(p)) {
            return null;
        }
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    private void startParsing(ArrayDeque<Raw> queue, Runnable onDone, int total) {
        if (queue.isEmpty()) {
            finishLoading(onDone, 0);
            return;
        }
        loadTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (incompatiblePlayerData || !plugin.isEnabled()) {
                loadTask.cancel();
                return;
            }
            int budget = plugin.settings().parsePerTick;
            while (budget-- > 0 && !queue.isEmpty() && !incompatiblePlayerData && plugin.isEnabled()) {
                parseOne(queue.poll());
            }
            if (incompatiblePlayerData || !plugin.isEnabled()) {
                loadTask.cancel();
                return;
            }
            if (queue.isEmpty()) {
                loadTask.cancel();
                finishLoading(onDone, total);
            }
        }, 1L, 1L);
    }

    private void finishLoading(Runnable onDone, int total) {
        ready = true;
        plugin.getLogger().info("Loaded " + players.size() + " player files (" + total + " read).");
        onDone.run();
    }

    private void parseOne(Raw raw) {
        PlayerDataCodec codec = codec();
        PlayerData pd;
        try {
            pd = tryParse(codec, raw.main(), raw.uuid(), "main file");
            if (pd == null && raw.bak() != null) {
                pd = tryParse(codec, raw.bak(), raw.uuid(), "backup");
                if (pd != null) {
                    plugin.getLogger().warning("Recovered " + raw.uuid() + " from its .bak backup.");
                    recoveredFromBackup.add(raw.uuid());
                    markDirty(raw.uuid());
                }
            }
        } catch (UnsupportedPlayerDataVersionException ex) {
            incompatiblePlayerData = true;
            plugin.getLogger().log(Level.SEVERE,
                    "Refusing to start with incompatible player data. No player files will be loaded or rewritten. " + ex.getMessage(), ex);
            if (loadTask != null) {
                loadTask.cancel();
            }
            Bukkit.getPluginManager().disablePlugin(plugin);
            return;
        }
        if (pd == null) {
            plugin.getLogger().severe("Player file " + raw.uuid() + " is unreadable and has no usable backup. Quarantining it.");
            quarantine(raw.uuid());
            return;
        }
        players.put(raw.uuid(), pd);
    }

    private PlayerData tryParse(PlayerDataCodec codec, String text, UUID id, String what) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return codec.deserialize(text, id);
        } catch (UnsupportedPlayerDataVersionException ex) {
            throw ex;
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not parse " + what + " of " + id + ": " + ex.getMessage());
            return null;
        }
    }

    private void quarantine(UUID id) {
        io.execute(() -> {
            long stamp = System.currentTimeMillis();
            Path main = dir.resolve(id + ".yml");
            Path backup = dir.resolve(id + ".bak");
            try {
                if (Files.exists(main)) {
                    Files.move(main, dir.resolve(id + ".corrupt-" + stamp), StandardCopyOption.REPLACE_EXISTING);
                }
                if (Files.exists(backup)) {
                    Files.move(backup, dir.resolve(id + ".bak.corrupt-" + stamp), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "Could not quarantine player data and backup for " + id, ex);
            }
        });
    }

    private PlayerDataCodec codec() {
        return new PlayerDataCodec(plugin.settings(), plugin.getLogger());
    }

    // ----------------------------------------------------------------- saving

    public void startAutosave() {
        stopAutosave();
        saveTask = Bukkit.getScheduler().runTaskTimer(plugin, this::pump, 40L, 2L);
    }

    public void stopAutosave() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
    }

    private void pump() {
        Settings s = plugin.settings();
        long now = System.currentTimeMillis();
        if (pendingSave.isEmpty() && !dirty.isEmpty() && now - lastBatch >= s.autosaveSeconds * 1000L) {
            pendingSave.addAll(dirty);
            dirty.clear();
            lastBatch = now;
        }
        int budget = s.serializationsPerTick;
        while (budget-- > 0 && !pendingSave.isEmpty()) {
            writeAsync(pendingSave.poll());
        }
    }

    /**
     * Persists one player's current snapshot before returning. Used only for external
     * economy transactions where an asynchronous save could permit a duplicate payout
     * after a crash. The caller must be on the server thread.
     */
    public void saveDurablyNow(UUID id) throws IOException {
        PlayerData pd = players.get(id);
        if (pd == null) throw new IOException("Player data is not loaded: " + id);
        String yaml = codec().serialize(pd);
        // Earlier asynchronous snapshots must finish first; otherwise an old queued
        // write could overwrite this durable post-sale snapshot after it returns.
        try {
            io.submit(() -> { }).get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while draining prior player writes", ex);
        } catch (java.util.concurrent.ExecutionException ex) {
            throw new IOException("Could not drain prior player writes", ex.getCause());
        }
        Path file = dir.resolve(id + ".yml");
        Path tmp = dir.resolve(id + ".yml.tmp");
        Path backup = dir.resolve(id + ".bak");
        Path backupTmp = dir.resolve(id + ".bak.tmp");
        Files.createDirectories(dir);
        writeDurably(tmp, yaml);
        if (plugin.settings().keepBackups && Files.exists(file) && !recoveredFromBackup.contains(id)) {
            Files.copy(file, backupTmp, StandardCopyOption.REPLACE_EXISTING);
            forceFile(backupTmp);
            moveReplacing(backupTmp, backup);
        }
        moveReplacing(tmp, file);
        recoveredFromBackup.remove(id);
        dirty.remove(id);
        pendingSave.remove(id);
        filesWritten++;
    }

    /** Queues an immediate (still asynchronous) write of one player. */
    public void saveSoon(UUID id) {
        dirty.remove(id);
        pendingSave.remove(id);
        writeAsync(id);
    }

    private void writeAsync(UUID id) {
        PlayerData pd = players.get(id);
        if (pd == null) {
            return;
        }
        // Snapshot Bukkit-owned state on the main thread; all filesystem checks and writes stay on IO.
        String yaml = codec().serialize(pd);
        boolean empty = pd.isEmptyData();
        boolean backups = plugin.settings().keepBackups;
        boolean preserveBackup = recoveredFromBackup.contains(id);
        io.execute(() -> write(id, yaml, backups, empty, preserveBackup));
    }

    private void write(UUID id, String yaml, boolean backups, boolean emptySnapshot, boolean preserveBackup) {
        long t0 = System.nanoTime();
        Path file = dir.resolve(id + ".yml");
        Path tmp = dir.resolve(id + ".yml.tmp");
        Path backup = dir.resolve(id + ".bak");
        Path backupTmp = dir.resolve(id + ".bak.tmp");
        try {
            Files.createDirectories(dir);
            if (emptySnapshot && !Files.exists(file)) {
                return;
            }

            writeDurably(tmp, yaml);
            if (backups && Files.exists(file) && !preserveBackup) {
                Files.copy(file, backupTmp, StandardCopyOption.REPLACE_EXISTING);
                forceFile(backupTmp);
                moveReplacing(backupTmp, backup);
            }
            moveReplacing(tmp, file);
            if (preserveBackup) recoveredFromBackup.remove(id);
            filesWritten++;
            lastWriteMs = (System.nanoTime() - t0) / 1_000_000L;
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save player file " + id + " (will retry on the next batch)", ex);
            // Keep the data marked so the next batch retries; the main-thread set is not touched here.
            try {
                Bukkit.getScheduler().runTask(plugin, () -> markDirty(id));
            } catch (IllegalStateException | org.bukkit.plugin.IllegalPluginAccessException late) {
                plugin.getLogger().severe("Player data write failed during shutdown for " + id + "; manual recovery may be required.");
            }
        } finally {
            deleteQuietly(tmp);
            deleteQuietly(backupTmp);
        }
    }

    private static void writeDurably(Path path, String content) throws IOException {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            channel.force(true);
        }
    }

    private static void forceFile(Path path) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    private static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Stale temp files are harmless; the next save truncates/replaces them.
        }
    }

    /** Writes every pending or dirty player now (still asynchronous). Returns how many were queued. */
    public int flushDirty() {
        java.util.Set<UUID> ids = new java.util.LinkedHashSet<>(dirty);
        ids.addAll(pendingSave);
        for (UUID id : ids) {
            saveSoon(id);
        }
        return ids.size();
    }

    public long lastWriteMs() {
        return lastWriteMs;
    }

    /** Flushes everything that is pending and waits for the IO thread. Used on disable. */
    public void shutdown() {
        stopAutosave();
        if (loadTask != null) {
            loadTask.cancel();
        }
        if (incompatiblePlayerData) {
            // A future-format file was detected. Do not flush even previously parsed players:
            // a backup-recovery dirty flag must never rewrite any file during this failed startup.
            io.shutdown();
            try {
                if (!io.awaitTermination(60, TimeUnit.SECONDS)) {
                    plugin.getLogger().severe("Timed out while stopping player IO after an incompatible data format was detected.");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return;
        }
        Set<UUID> all = new LinkedHashSet<>(pendingSave);
        all.addAll(dirty);
        pendingSave.clear();
        dirty.clear();
        for (UUID id : all) {
            try {
                writeAsync(id);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not serialise " + id + " on shutdown", ex);
            }
        }
        io.shutdown();
        try {
            if (!io.awaitTermination(60, TimeUnit.SECONDS)) {
                plugin.getLogger().severe("Timed out while writing player files on shutdown.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
