package com.minesource.sourceminions.qa;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.engine.ProtectionService;
import com.minesource.sourceminions.engine.EconomyJournal;
import com.minesource.sourceminions.item.ItemFactory;
import com.minesource.sourceminions.listener.MinionListener;
import com.minesource.sourceminions.model.Destination;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.MinionStatus;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.permissions.PermissionAttachment;

import java.util.UUID;
import java.lang.reflect.Method;

public final class PaperQaPlugin extends JavaPlugin implements Listener {

    private int itemSpawnsAllowedBeforeCancel = -1;
    private int itemSpawnEventsSeen;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("paperqa").setExecutor((sender, command, label, args) -> {
            if (args.length != 2) {
                sender.sendMessage("Usage: /paperqa <visual|chunk|chunkphysical|logistics|protection|protectionreal|dropfailure|pickupunloaded|deletefailure|benchmark|durable|journal> <minion-uuid>");
                return true;
            }
            try {
                SourceMinionsPlugin source = (SourceMinionsPlugin) Bukkit.getPluginManager().getPlugin("SourceMinions");
                if (source == null || !source.isStarted()) throw new IllegalStateException("SourceMinions is not ready");
                Minion minion = "first".equalsIgnoreCase(args[1])
                        ? source.minions().all().stream().filter(candidate -> candidate.placed).findFirst().orElse(null)
                        : source.minions().get(UUID.fromString(args[1]));
                if (minion == null || !minion.placed) throw new IllegalStateException("Placed test minion not found");
                switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                    case "visual" -> testVisualSize(source, minion);
                    case "chunk" -> testChunkLifecycle(source, minion);
                    case "chunkphysical" -> testPhysicalChunkUnload(source, minion);
                    case "logistics" -> testLogistics(source, minion);
                    case "protection" -> testProtection(source, minion);
                    case "protectionreal" -> testRealProtectionAdapters(source, minion);
                    case "dropfailure" -> testDropSpawnFailure(source, minion);
                    case "pickupunloaded" -> testPickupUnloaded(source, minion);
                    case "deletefailure" -> testDeleteDropFailure(source, minion);
                    case "benchmark" -> testScaleBenchmark(source, minion);
                    case "durable" -> {
                        source.store().markDirty(minion.owner);
                        int written = source.store().flushDirty();
                        getLogger().info("PAPER_QA_DURABLE_SAVED files=" + written);
                        if (written < 1) throw new IllegalStateException("Durable test did not flush the player file");
                    }
                    case "journal" -> testEconomyJournal(source, minion);
                    default -> throw new IllegalArgumentException("Unknown Paper QA scenario: " + args[0]);
                }
            } catch (Throwable error) {
                getLogger().severe("PAPER_QA_FAIL " + error);
                error.printStackTrace();
            }
            return true;
        });
        getLogger().info("Paper QA helper enabled.");
    }

    private void testVisualSize(SourceMinionsPlugin source, Minion minion) {
        source.stands().refresh(minion);
        org.bukkit.entity.Entity entity = minion.standId == null ? null : Bukkit.getEntity(minion.standId);
        if (!(entity instanceof ArmorStand stand) || !stand.isValid()) {
            throw new IllegalStateException("Placed minion does not have a live armor stand");
        }
        boolean expected = source.settings().standSmall;
        if (stand.isSmall() != expected) {
            throw new IllegalStateException("Minion stand size mismatch: expected small=" + expected
                    + ", actual=" + stand.isSmall());
        }
        getLogger().info("PAPER_QA_VISUAL_SIZE_PASS small=" + stand.isSmall());
    }

    private void testEconomyJournal(SourceMinionsPlugin source, Minion minion) throws Exception {
        EconomyJournal journal = new EconomyJournal(source.getDataFolder().toPath().resolve("data"));
        if (!journal.isLocked(minion)) {
            journal.begin(minion, "1.00", 1);
            if (!source.economy().hasPendingSale(minion)) {
                throw new IllegalStateException("Economy service did not observe the durable marker");
            }
            int[] moved = new int[1];
            if (source.ops().collectAll(Bukkit.getPlayer(minion.owner), minion, moved)
                    != com.minesource.sourceminions.manager.MinionOps.Result.ECONOMY_PENDING
                    || source.ops().takeSlot(Bukkit.getPlayer(minion.owner), minion, 0)
                    != com.minesource.sourceminions.manager.MinionOps.Result.ECONOMY_PENDING) {
                throw new IllegalStateException("Vault withdrawal was not blocked by an unresolved economy marker");
            }
            if (source.minions().pickup(Bukkit.getPlayer(minion.owner), minion)
                    != com.minesource.sourceminions.manager.MinionManager.PickupResult.ECONOMY_PENDING
                    || source.minions().delete(minion, false, false)) {
                throw new IllegalStateException("Pickup/delete was not blocked by an unresolved economy marker");
            }
            getLogger().info("PAPER_QA_ECONOMY_JOURNAL_CREATED id=" + minion.id);
            return;
        }
        if (source.ops().collectAll(Bukkit.getPlayer(minion.owner), minion, new int[1])
                != com.minesource.sourceminions.manager.MinionOps.Result.ECONOMY_PENDING
                || source.ops().takeSlot(Bukkit.getPlayer(minion.owner), minion, 0)
                != com.minesource.sourceminions.manager.MinionOps.Result.ECONOMY_PENDING
                || source.minions().pickup(Bukkit.getPlayer(minion.owner), minion)
                != com.minesource.sourceminions.manager.MinionManager.PickupResult.ECONOMY_PENDING
                || source.minions().delete(minion, false, false)) {
            throw new IllegalStateException("Recovered economy marker did not keep vault operations locked");
        }
        journal.complete(minion);
        if (journal.isLocked(minion)) throw new IllegalStateException("Economy marker did not clear after reconciliation");
        getLogger().info("PAPER_QA_ECONOMY_JOURNAL_RECOVERY_PASS id=" + minion.id);
    }

    private void testChunkLifecycle(SourceMinionsPlugin source, Minion minion) {
        World world = source.minions().world(minion);
        if (world == null) throw new IllegalStateException("Minion world is unavailable");
        for (int i = 0; i < minion.vault.size(); i++) minion.vault.set(i, null);
        source.store().markDirty(minion.owner);
        long producedBefore = minion.stats.totalProduced;
        int cx = minion.x >> 4;
        int cz = minion.z >> 4;
        if (!world.isChunkLoaded(cx, cz)) world.loadChunk(cx, cz);
        org.bukkit.Chunk chunk = world.getChunkAt(cx, cz);

        // Dispatch the same Bukkit lifecycle events through the real plugin manager. Paper's
        // test runner may retain tickets for generated chunks, so physical unload is not assumed.
        Bukkit.getPluginManager().callEvent(new org.bukkit.event.world.ChunkUnloadEvent(chunk));
        if (!minion.parked || minion.status != MinionStatus.UNLOADED) {
            throw new IllegalStateException("Minion did not park as UNLOADED after ChunkUnloadEvent: " + minion.status);
        }
        getLogger().info("PAPER_QA_CHUNK_UNLOAD_EVENT parked=true status=" + minion.status);

        Bukkit.getPluginManager().callEvent(new org.bukkit.event.world.ChunkLoadEvent(chunk, false));
        if (minion.parked) {
            throw new IllegalStateException("Minion did not wake after ChunkLoadEvent");
        }
        getLogger().info("PAPER_QA_CHUNK_LOAD_EVENT parked=false");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (minion.parked || minion.stats.totalProduced <= producedBefore
                    || minion.status != MinionStatus.WORKING) {
                getLogger().severe("PAPER_QA_FAIL chunk load event did not resume work: parked="
                        + minion.parked + " status=" + minion.status + " produced="
                        + minion.stats.totalProduced + " before=" + producedBefore);
                return;
            }
            getLogger().info("PAPER_QA_CHUNK_WORK_RESUMED status=" + minion.status
                    + " produced=" + minion.stats.totalProduced);
        }, 20L * 28L);
    }

    private void testPhysicalChunkUnload(SourceMinionsPlugin source, Minion minion) {
        World world = source.minions().world(minion);
        if (world == null) throw new IllegalStateException("Physical chunk test world is unavailable");

        // Explicitly load a remote empty chunk, then use Paper's queued unload API.
        // unloadChunkRequest removes the temporary plugin load ticket; the actual unload
        // occurs asynchronously through the chunk scheduler, so verify it on later ticks.
        final int chunkX = 30000;
        final int chunkZ = 30000;
        if (world.isChunkLoaded(chunkX, chunkZ)) {
            throw new IllegalStateException("Physical chunk test location unexpectedly started loaded");
        }
        if (!world.loadChunk(chunkX, chunkZ, true) || !world.isChunkLoaded(chunkX, chunkZ)) {
            throw new IllegalStateException("Paper did not load the physical chunk fixture");
        }
        if (!world.unloadChunkRequest(chunkX, chunkZ)) {
            throw new IllegalStateException("Paper rejected the physical chunk unload request");
        }

        final int[] waitedTicks = {0};
        final org.bukkit.scheduler.BukkitTask[] poll = new org.bukkit.scheduler.BukkitTask[1];
        poll[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            waitedTicks[0]++;
            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                getLogger().info("PAPER_QA_CHUNK_PHYSICAL_UNLOAD_PASS chunk=" + chunkX + "," + chunkZ
                        + " waited-ticks=" + waitedTicks[0]);
                org.bukkit.Chunk reloaded = world.getChunkAt(chunkX, chunkZ);
                if (reloaded == null || !world.isChunkLoaded(chunkX, chunkZ)) {
                    getLogger().severe("PAPER_QA_FAIL physical chunk reload did not restore the chunk");
                } else {
                    getLogger().info("PAPER_QA_CHUNK_PHYSICAL_RELOAD_PASS chunk=" + chunkX + "," + chunkZ);
                }
                poll[0].cancel();
                return;
            }
            if (waitedTicks[0] >= 200) {
                getLogger().severe("PAPER_QA_FAIL Paper did not physically unload the queued chunk after "
                        + waitedTicks[0] + " ticks");
                poll[0].cancel();
            }
        }, 1L, 1L);
    }

    private void testScaleBenchmark(SourceMinionsPlugin source, Minion fixture) {
        Player owner = Bukkit.getPlayer(fixture.owner);
        World world = source.minions().world(fixture);
        if (owner == null || world == null) throw new IllegalStateException("Benchmark owner/world unavailable");

        final int count = 512;
        final int columns = 16;
        final int rows = count / columns;
        final int baseX = 128;
        final int baseZ = 128;
        final int minCx = (baseX - 2) >> 4;
        final int maxCx = (baseX + (columns - 1) * 6 + 2) >> 4;
        final int minCz = (baseZ - 2) >> 4;
        final int maxCz = (baseZ + (rows - 1) * 6 + 2) >> 4;
        java.util.List<int[]> ticketChunks = new java.util.ArrayList<>();
        java.util.List<java.util.concurrent.CompletableFuture<Void>> loads = new java.util.ArrayList<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                // Acquire a plugin ticket on the server thread immediately after each async
                // load completes, before Paper can unload the now-unreferenced chunk.
                loads.add(loadAndTicketChunk(world, cx, cz, ticketChunks));
            }
        }
        java.util.concurrent.CompletableFuture.allOf(
                loads.toArray(new java.util.concurrent.CompletableFuture[0]))
                .whenComplete((ignored, error) -> Bukkit.getScheduler().runTask(this, () -> {
                    if (error != null) {
                        for (int[] chunk : ticketChunks) {
                            world.removePluginChunkTicket(chunk[0], chunk[1], this);
                        }
                        getLogger().severe("PAPER_QA_FAIL scale benchmark chunk preparation: " + error);
                        return;
                    }
                    runScaleBenchmarkLoaded(source, owner, world, count, columns, rows,
                            baseX, baseZ, ticketChunks);
                }));
    }

    @SuppressWarnings("unchecked")
    private java.util.concurrent.CompletableFuture<org.bukkit.Chunk> loadChunkAsync(World world, int x, int z) {
        try {
            // Paper exposes asynchronous chunk loading; use reflection so the main plugin and
            // QA helper still compile against the public Spigot API.
            java.lang.reflect.Method method = world.getClass().getMethod(
                    "getChunkAtAsync", int.class, int.class, boolean.class);
            Object result = method.invoke(world, x, z, true);
            if (result instanceof java.util.concurrent.CompletableFuture<?> future) {
                return (java.util.concurrent.CompletableFuture<org.bukkit.Chunk>) future;
            }
            return java.util.concurrent.CompletableFuture.failedFuture(
                    new IllegalStateException("Paper getChunkAtAsync returned an unsupported result"));
        } catch (ReflectiveOperationException error) {
            return java.util.concurrent.CompletableFuture.failedFuture(
                    new IllegalStateException("Paper asynchronous chunk loading is unavailable", error));
        }
    }

    private java.util.concurrent.CompletableFuture<Void> loadAndTicketChunk(
            World world, int x, int z, java.util.List<int[]> ticketChunks) {
        java.util.concurrent.CompletableFuture<Void> ticketed = new java.util.concurrent.CompletableFuture<>();
        loadChunkAsync(world, x, z).whenComplete((chunk, error) -> {
            if (error != null) {
                ticketed.completeExceptionally(error);
                return;
            }
            Bukkit.getScheduler().runTask(this, () -> {
                try {
                    world.addPluginChunkTicket(x, z, this);
                    ticketChunks.add(new int[]{x, z});
                    ticketed.complete(null);
                } catch (Throwable ticketError) {
                    ticketed.completeExceptionally(ticketError);
                }
            });
        });
        return ticketed;
    }

    private void runScaleBenchmarkLoaded(SourceMinionsPlugin source, Player owner, World world,
                                         int count, int columns, int rows, int baseX, int baseZ,
                                         java.util.List<int[]> ticketChunks) {
        java.util.List<Minion> created = new java.util.ArrayList<>();
        final int y = 90;
        final int[] checkpoints = {128, 256, 512};
        final long[] placementMs = new long[checkpoints.length];
        final long[] heapUsedMb = new long[checkpoints.length];
        PermissionAttachment bypass = owner.addAttachment(this);
        bypass.setPermission("sourceminions.bypass.limit", true);
        long started = System.nanoTime();
        try {
            for (int[] chunk : ticketChunks) {
                if (!world.isChunkLoaded(chunk[0], chunk[1])) {
                    throw new IllegalStateException("Ticketed benchmark chunk is no longer loaded: "
                            + chunk[0] + "," + chunk[1]);
                }
            }
            ItemFactory.Info info = new ItemFactory.Info(ItemFactory.Kind.MINION, "cobblestone", 1, null, 0);
            int checkpointIndex = 0;
            Runtime runtime = Runtime.getRuntime();
            for (int index = 0; index < count; index++) {
                int x = baseX + (index % columns) * 6;
                int z = baseZ + (index / columns) * 6;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        world.getBlockAt(x + dx, y, z + dz).setType(Material.AIR, false);
                        world.getBlockAt(x + dx, y + 1, z + dz).setType(Material.AIR, false);
                    }
                }
                world.getBlockAt(x, y - 1, z).setType(Material.STONE, false);
                Block target = world.getBlockAt(x, y, z);
                com.minesource.sourceminions.manager.MinionManager.PlaceResult result =
                        source.minions().place(owner, info, target.getLocation());
                if (result != com.minesource.sourceminions.manager.MinionManager.PlaceResult.OK) {
                    throw new IllegalStateException("Could not place benchmark minion " + index + ": " + result);
                }
                Minion placed = source.minions().at(target);
                if (placed == null) throw new IllegalStateException("Placed benchmark minion was not indexed");
                created.add(placed);

                if (checkpointIndex < checkpoints.length && created.size() == checkpoints[checkpointIndex]) {
                    placementMs[checkpointIndex] = (System.nanoTime() - started) / 1_000_000L;
                    heapUsedMb[checkpointIndex] = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
                    getLogger().info("PAPER_QA_BENCHMARK_STAGE count=" + checkpoints[checkpointIndex]
                            + " placement-ms=" + placementMs[checkpointIndex]
                            + " heap-used-mb=" + heapUsedMb[checkpointIndex]);
                    checkpointIndex++;
                }
            }
            getLogger().info("PAPER_QA_BENCHMARK_PLACED count=" + created.size()
                    + " placement-ms=" + placementMs[2]);
            Bukkit.getScheduler().runTaskLater(this, () -> {
                int producing = 0;
                for (Minion benchmarkMinion : created) {
                    if (benchmarkMinion.placed && !benchmarkMinion.parked
                            && benchmarkMinion.stats.totalProduced > 0) producing++;
                }
                finishScaleBenchmark(source, owner, world, created, ticketChunks, bypass,
                        producing, count, placementMs, heapUsedMb);
            }, 20L * 60L);
        } catch (Throwable error) {
            for (Minion benchmarkMinion : created) source.minions().delete(benchmarkMinion, false, false);
            for (int[] chunk : ticketChunks) world.removePluginChunkTicket(chunk[0], chunk[1], this);
            bypass.remove();
            getLogger().severe("PAPER_QA_FAIL scale benchmark: " + error);
            error.printStackTrace();
        }
    }

    private void finishScaleBenchmark(SourceMinionsPlugin source, Player owner, World world,
                                       java.util.List<Minion> created, java.util.List<int[]> ticketChunks,
                                       PermissionAttachment bypass, int producing, int count,
                                       long[] placementMs, long[] heapUsedMb) {
        int[] cursor = {0};
        boolean[] clean = {true};
        Runnable[] batch = new Runnable[1];
        batch[0] = () -> {
            int end = Math.min(cursor[0] + 32, created.size());
            while (cursor[0] < end) {
                if (!source.minions().delete(created.get(cursor[0]), false, false)) clean[0] = false;
                cursor[0]++;
            }
            if (cursor[0] < created.size()) {
                Bukkit.getScheduler().runTaskLater(this, batch[0], 1L);
                return;
            }
            for (int[] chunk : ticketChunks) world.removePluginChunkTicket(chunk[0], chunk[1], this);
            bypass.remove();
            if (producing < count || !clean[0]) {
                getLogger().severe("PAPER_QA_FAIL scale benchmark: placed=" + created.size()
                        + " producing=" + producing + " cleanup=" + clean[0]);
                return;
            }
            source.store().markDirty(owner.getUniqueId());
            source.store().saveSoon(owner.getUniqueId());
            getLogger().info("PAPER_QA_BENCHMARK_PASS placed=" + count + " producing=" + producing
                    + " placement-ms-128=" + placementMs[0] + " placement-ms-256=" + placementMs[1]
                    + " placement-ms-512=" + placementMs[2] + " heap-used-mb-128=" + heapUsedMb[0]
                    + " heap-used-mb-256=" + heapUsedMb[1] + " heap-used-mb-512=" + heapUsedMb[2]
                    + " cleanup=true cleanup-batch=32");
        };
        Bukkit.getScheduler().runTask(this, batch[0]);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemSpawn(ItemSpawnEvent event) {
        itemSpawnEventsSeen++;
        if (itemSpawnsAllowedBeforeCancel < 0) return;
        if (itemSpawnsAllowedBeforeCancel == 0) {
            event.setCancelled(true);
            itemSpawnsAllowedBeforeCancel = -1;
        } else {
            itemSpawnsAllowedBeforeCancel--;
        }
    }

    private void testDropSpawnFailure(SourceMinionsPlugin source, Minion minion) {
        World world = source.minions().world(minion);
        if (world == null || !world.isChunkLoaded(minion.x >> 4, minion.z >> 4)) {
            throw new IllegalStateException("DROP failure fixture minion chunk is not loaded");
        }
        int oldBudget = source.settings().maxDropItems;
        try {
            source.settings().maxDropItems = 256;
            minion.pendingDrops.clear();
            minion.pendingDrops.put(Material.COBBLESTONE, 130L);
            source.store().markDirty(minion.owner);

            // Allow one stack (64), cancel the next ItemSpawnEvent, and verify only the
            // already-created stack is acknowledged while the untouched remainder stays queued.
            itemSpawnEventsSeen = 0;
            itemSpawnsAllowedBeforeCancel = 1;
            long firstPass = source.production().flushPendingDrops(minion);
            getLogger().info("PAPER_QA_ITEMSPAWN_EVENTS seen=" + itemSpawnEventsSeen);
            long pendingAfterFailure = minion.pendingDrops.getOrDefault(Material.COBBLESTONE, 0L);
            if (firstPass != 64 || pendingAfterFailure != 66) {
                throw new IllegalStateException("Partial DROP spawn failure lost or miscounted items: spawned="
                        + firstPass + " pending=" + pendingAfterFailure);
            }

            itemSpawnsAllowedBeforeCancel = -1;
            long recoveryPass = source.production().flushPendingDrops(minion);
            if (recoveryPass != 66 || minion.pendingDrops.containsKey(Material.COBBLESTONE)) {
                throw new IllegalStateException("Pending DROP remainder did not recover after spawn cancellation: "
                        + recoveryPass + " items");
            }
            Location center = new Location(world, minion.x + 0.5, minion.y + 0.3, minion.z + 0.5);
            for (org.bukkit.entity.Entity entity : world.getNearbyEntities(center, 3, 3, 3)) {
                if (entity instanceof Item item && item.getItemStack().getType() == Material.COBBLESTONE) {
                    item.remove();
                }
            }
            source.store().markDirty(minion.owner);
            getLogger().info("PAPER_QA_DROP_FAILURE_PASS first-stack=64 pending-after-cancel=66 recovery=66");
        } finally {
            itemSpawnsAllowedBeforeCancel = -1;
            source.settings().maxDropItems = oldBudget;
        }
    }

    private void testPickupUnloaded(SourceMinionsPlugin source, Minion fixture) {
        Player owner = Bukkit.getPlayer(fixture.owner);
        World world = source.minions().world(fixture);
        if (owner == null || world == null) throw new IllegalStateException("Pickup test owner/world unavailable");

        final int x = 1599;
        final int z = 1599;
        final int y = 90;
        org.bukkit.Location originalLocation = owner.getLocation().clone();
        PermissionAttachment bypass = owner.addAttachment(this);
        bypass.setPermission("sourceminions.bypass.limit", true);
        Minion candidate = null;
        try {
            owner.teleport(new org.bukkit.Location(world, 4096.5, 120.0, 4096.5));
            int cx = x >> 4;
            int cz = z >> 4;
            world.loadChunk(cx, cz);
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    world.getBlockAt(x + dx, y, z + dz).setType(Material.AIR, false);
                    world.getBlockAt(x + dx, y + 1, z + dz).setType(Material.AIR, false);
                }
            }
            world.getBlockAt(x, y - 1, z).setType(Material.STONE, false);
            Block target = world.getBlockAt(x, y, z);
            ItemFactory.Info info = new ItemFactory.Info(ItemFactory.Kind.MINION, "cobblestone", 1, null, 0);
            com.minesource.sourceminions.manager.MinionManager.PlaceResult placed =
                    source.minions().place(owner, info, target.getLocation());
            if (placed != com.minesource.sourceminions.manager.MinionManager.PlaceResult.OK) {
                throw new IllegalStateException("Could not place pickup safety fixture: " + placed);
            }
            candidate = source.minions().at(target);
            if (candidate == null || !candidate.placed) {
                throw new IllegalStateException("Pickup safety fixture was not indexed");
            }

            // Deterministically model an unavailable work-area chunk. Paper may retain
            // chunks for region/entity lifecycle reasons even after unloadChunkRequest;
            // this directly exercises the same no-load guard used by production pickup.
            long[] originalChunks = candidate.areaChunks;
            int missingCx = 30000;
            int missingCz = 30000;
            if (world.isChunkLoaded(missingCx, missingCz)) {
                throw new IllegalStateException("Synthetic unavailable chunk unexpectedly loaded");
            }
            candidate.areaChunks = java.util.Arrays.copyOf(originalChunks, originalChunks.length + 1);
            candidate.areaChunks[originalChunks.length] =
                    com.minesource.sourceminions.util.Area.pack(missingCx, missingCz);
            long originalMask = candidate.placedMask;
            try {
                com.minesource.sourceminions.manager.MinionManager.PickupResult result =
                        source.minions().pickup(owner, candidate);
                if (result != com.minesource.sourceminions.manager.MinionManager.PickupResult.AREA_UNLOADED) {
                    throw new IllegalStateException("Pickup did not reject unavailable work area: " + result);
                }
                if (!candidate.placed || candidate.placedMask != originalMask
                        || source.minions().get(candidate.id) != candidate
                        || world.isChunkLoaded(missingCx, missingCz)) {
                    throw new IllegalStateException("Rejected pickup changed minion state or loaded an unavailable chunk");
                }
                getLogger().info("PAPER_QA_PICKUP_UNLOADED_PASS result=AREA_UNLOADED indexed=true mask-preserved=true no-forced-load=true");
            } finally {
                candidate.areaChunks = originalChunks;
            }

            if (!source.minions().delete(candidate, false)) {
                throw new IllegalStateException("Could not clean up pickup safety fixture");
            }
            world.getBlockAt(x, y - 1, z).setType(Material.AIR, false);
            source.store().markDirty(owner.getUniqueId());
        } catch (Throwable error) {
            getLogger().severe("PAPER_QA_FAIL pickup unavailable-area test: " + error);
            error.printStackTrace();
        } finally {
            if (candidate != null && candidate.placed) source.minions().delete(candidate, false);
            bypass.remove();
            owner.teleport(originalLocation);
        }
    }

    private void testDeleteDropFailure(SourceMinionsPlugin source, Minion minion) {
        World world = source.minions().world(minion);
        if (world == null || !world.isChunkLoaded(minion.x >> 4, minion.z >> 4)) {
            throw new IllegalStateException("Admin delete rollback fixture chunk is not loaded");
        }
        java.util.List<ItemStack> originalVault = minion.vault.snapshot();
        Location center = new Location(world, minion.x + 0.5, minion.y + 0.3, minion.z + 0.5);
        for (org.bukkit.entity.Entity entity : world.getNearbyEntities(center, 3, 3, 3)) {
            if (entity instanceof Item item && item.getItemStack().getType() == Material.COBBLESTONE) item.remove();
        }

        try {
            clearVault(minion);
            if (minion.vault.addMaterial(Material.COBBLESTONE, 65) != 0) {
                throw new IllegalStateException("Could not seed two-stack admin delete rollback fixture");
            }
            itemSpawnEventsSeen = 0;
            itemSpawnsAllowedBeforeCancel = 1; // allow first stack, cancel the second
            boolean deleted = source.minions().delete(minion, true);
            itemSpawnsAllowedBeforeCancel = -1;

            int remainingDrops = 0;
            for (org.bukkit.entity.Entity entity : world.getNearbyEntities(center, 3, 3, 3)) {
                if (entity instanceof Item item && item.getItemStack().getType() == Material.COBBLESTONE) {
                    remainingDrops++;
                    item.remove();
                }
            }
            if (deleted || !minion.placed || source.minions().get(minion.id) != minion
                    || minion.vault.count(Material.COBBLESTONE) != 65
                    || itemSpawnEventsSeen < 2 || remainingDrops != 0) {
                throw new IllegalStateException("Cancelled admin drop did not roll back spawned entities and retain all contents: deleted="
                        + deleted + " events=" + itemSpawnEventsSeen + " remainingDrops=" + remainingDrops
                        + " vault=" + minion.vault.count(Material.COBBLESTONE));
            }
            getLogger().info("PAPER_QA_DELETE_DROP_ROLLBACK_PASS cancelled-second-stack=true first-stack-removed=true vault-preserved=65 minion-retained=true");
        } finally {
            itemSpawnsAllowedBeforeCancel = -1;
            clearVault(minion);
            for (ItemStack stack : originalVault) minion.vault.add(stack);
            for (org.bukkit.entity.Entity entity : world.getNearbyEntities(center, 3, 3, 3)) {
                if (entity instanceof Item item && item.getItemStack().getType() == Material.COBBLESTONE) item.remove();
            }
            source.store().markDirty(minion.owner);
        }
    }

    private void testRealProtectionAdapters(SourceMinionsPlugin source, Minion minion) throws ReflectiveOperationException {
        Player owner = Bukkit.getPlayer(minion.owner);
        World world = source.minions().world(minion);
        if (owner == null || world == null) throw new IllegalStateException("Real protection test owner/world unavailable");

        String[] required = {"WorldEdit", "WorldGuard", "GriefPrevention", "BentoBox", "SuperiorSkyblock2"};
        for (String name : required) {
            org.bukkit.plugin.Plugin dependency = Bukkit.getPluginManager().getPlugin(name);
            if (dependency == null || !dependency.isEnabled()) {
                throw new IllegalStateException("Real protection dependency is missing or disabled: " + name);
            }
        }

        source.protection().reload();
        minion.invalidate();
        Block workBlock = world.getBlockAt(minion.x, minion.y, minion.z);
        Block container = world.getBlockAt(minion.x + 1, minion.y, minion.z);
        if (!source.protection().canBuild(owner, workBlock)) {
            throw new IllegalStateException("Real protection APIs rejected the unclaimed wilderness build check");
        }
        if (!source.protection().canWork(minion)) {
            throw new IllegalStateException("Real protection APIs rejected the owner's work-area check");
        }
        boolean worldGuardContainer = invokeContainerPolicy(source, "WorldGuardHook", minion.owner, container);
        boolean griefPreventionContainer = invokeContainerPolicy(source, "GriefPreventionHook", minion.owner, container);
        boolean bentoBoxContainer = invokeContainerPolicy(source, "BentoBoxHook", minion.owner, container);
        boolean superiorSkyblockContainer = invokeContainerPolicy(
                source, "SuperiorSkyblockHook", minion.owner, container);
        boolean expectedContainerAccess = worldGuardContainer && griefPreventionContainer
                && bentoBoxContainer && superiorSkyblockContainer;
        boolean actualContainerAccess = source.protection().canAccessContainer(minion, container);
        if (actualContainerAccess != expectedContainerAccess) {
            throw new IllegalStateException("Protection facade container access=" + actualContainerAccess
                    + " differs from real adapter decisions (WorldGuard=" + worldGuardContainer
                    + ", GriefPrevention=" + griefPreventionContainer
                    + ", BentoBox=" + bentoBoxContainer
                    + ", SuperiorSkyblock2=" + superiorSkyblockContainer + ") in world " + world.getName());
        }

        testWorldGuardClaimRoles(source, owner, world, minion.x + 30000, minion.y, minion.z + 30000);
        testGriefPreventionClaimRoles(owner, world, minion.x + 31000, minion.y, minion.z + 31000);
        testBentoBoxIslandRoles(owner, minion.x + 32000, minion.y, minion.z + 32000);

        Player member = Bukkit.getPlayerExact("MinionMemberQA");
        Player visitor = Bukkit.getPlayerExact("MinionVisitorQA");
        if (member == null || visitor == null) {
            throw new IllegalStateException("SuperiorSkyblock2 owner/member/visitor test players are not all online");
        }
        testSuperiorSkyblockIslandRoles(owner, member, visitor, () ->
                getLogger().info("PAPER_QA_REAL_PROTECTION_PASS worldedit=7.3.16 worldguard=7.0.14"
                        + " griefprevention=16.18.4 bentobox=3.7.4 superiorskyblock=2026.4"
                        + " container-worldguard=" + worldGuardContainer
                        + " container-griefprevention=" + griefPreventionContainer
                        + " container-bentobox=" + bentoBoxContainer
                        + " container-superiorskyblock=" + superiorSkyblockContainer
                        + " superiorskyblock-island-roles=owner-member-visitor world=" + world.getName()));
    }


    /**
     * Creates a temporary real SuperiorSkyblock2 island using the official public API, sets
     * the default member role as the requirement for actual configured block privileges, and
     * verifies owner/member/visitor decisions through the production reflection hook.
     */
    private void testSuperiorSkyblockIslandRoles(Player owner, Player member, Player visitor, Runnable success) {
        final String pluginName = "SuperiorSkyblock2";
        final org.bukkit.plugin.Plugin dependency = Bukkit.getPluginManager().getPlugin(pluginName);
        if (dependency == null || !dependency.isEnabled()) {
            throw new IllegalStateException("SuperiorSkyblock2 is not enabled for island-role test");
        }
        final ClassLoader loader = dependency.getClass().getClassLoader();
        final Object api;
        final Object ownerSuperior;
        final Object memberSuperior;
        final Object visitorSuperior;
        final Object grid;
        final Class<?> apiClass;
        final Class<?> superiorPlayerClass;
        final Class<?> islandClass;
        final Class<?> builderClass;
        final Class<?> gridClass;
        final Class<?> roleClass;
        final Class<?> privilegeClass;
        final Class<?> islandFlagClass;
        final Object memberRole;
        final java.util.Set<String> requiredNames = new java.util.LinkedHashSet<>();
        final java.util.Set<Object> privileges = new java.util.LinkedHashSet<>();

        try {
            apiClass = Class.forName("com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI", true, loader);
            superiorPlayerClass = Class.forName(
                    "com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer", true, loader);
            islandClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.Island", true, loader);
            builderClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.Island$Builder", true, loader);
            gridClass = Class.forName("com.bgsoftware.superiorskyblock.api.handlers.GridManager", true, loader);
            roleClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.PlayerRole", true, loader);
            privilegeClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.IslandPrivilege", true, loader);
            islandFlagClass = Class.forName("com.bgsoftware.superiorskyblock.api.island.IslandFlag", true, loader);

            ownerSuperior = apiClass.getMethod("getPlayer", Player.class).invoke(null, owner);
            memberSuperior = apiClass.getMethod("getPlayer", Player.class).invoke(null, member);
            visitorSuperior = apiClass.getMethod("getPlayer", Player.class).invoke(null, visitor);
            if (ownerSuperior == null || memberSuperior == null || visitorSuperior == null) {
                throw new IllegalStateException("SuperiorSkyblock2 has not loaded all three online QA players");
            }

            Object ownerIsland = superiorPlayerClass.getMethod("getIsland").invoke(ownerSuperior);
            if (ownerIsland != null) {
                throw new IllegalStateException("SuperiorSkyblock2 owner QA player already owns an island; refusing to overwrite it");
            }

            api = apiClass;
            grid = apiClass.getMethod("getGrid").invoke(null);
            Object rolesManager = apiClass.getMethod("getRoles").invoke(null);
            Class<?> rolesManagerClass = Class.forName(
                    "com.bgsoftware.superiorskyblock.api.handlers.RolesManager", true, loader);
            memberRole = rolesManagerClass.getMethod("getDefaultRole").invoke(rolesManager);
            Object guestRole = rolesManagerClass.getMethod("getGuestRole").invoke(rolesManager);
            if (memberRole == null || guestRole == null) {
                throw new IllegalStateException("SuperiorSkyblock2 member/guest roles are unavailable");
            }

            Class<?> settingsClass = Class.forName(
                    "com.bgsoftware.superiorskyblock.api.config.SettingsManager", true, loader);
            Class<?> mapperClass = Class.forName(
                    "com.bgsoftware.superiorskyblock.api.config.SettingsManager$CategoriesMapper", true, loader);
            Class<?> keyClass = Class.forName("com.bgsoftware.superiorskyblock.api.key.Key", true, loader);
            Class<?> categoryClass = Class.forName("com.bgsoftware.superiorskyblock.api.key.KeyCategory", true, loader);
            Class<?> actionClass = Class.forName(
                    "com.bgsoftware.superiorskyblock.api.key.KeyCategory$Action", true, loader);

            Object settings = apiClass.getMethod("getSettings").invoke(null);
            Object mapper = settingsClass.getMethod("getBlockCategoriesMapping").invoke(settings);
            Object allCategory = mapperClass.getMethod("getCategoryByName", String.class).invoke(mapper, "ALL");
            if (allCategory == null) {
                throw new IllegalStateException("SuperiorSkyblock2 ALL block category is unavailable");
            }

            java.util.Set<Object> categories = new java.util.LinkedHashSet<>();
            categories.add(allCategory);
            Method categoryLookup = mapperClass.getMethod("getCategories", keyClass);
            Method keyOfMaterial = keyClass.getMethod("of", Material.class);
            for (Material material : new Material[]{Material.STONE, Material.CHEST}) {
                Object key = keyOfMaterial.invoke(null, material);
                Object mapped = categoryLookup.invoke(mapper, key);
                if (mapped instanceof java.util.Collection<?> collection) categories.addAll(collection);
            }

            Method getRequiredPrivilege = categoryClass.getMethod("getRequiredPrivilege", actionClass);
            Method getRequiredFlag = categoryClass.getMethod("getRequiredFlag", actionClass);
            Method setRolePermission = builderClass.getMethod("setRolePermission", privilegeClass, roleClass);
            Method setIslandFlag = builderClass.getMethod("setIslandFlag", islandFlagClass, boolean.class);

            Object[] actions = new Object[3];
            String[] actionNames = {"PLACE", "BREAK", "INTERACT"};
            for (int index = 0; index < actionNames.length; index++) {
                @SuppressWarnings({"rawtypes", "unchecked"})
                Object action = Enum.valueOf((Class) actionClass, actionNames[index]);
                actions[index] = action;
            }

            Object factory = apiClass.getMethod("getFactory").invoke(null);
            Class<?> factoryClass = Class.forName(
                    "com.bgsoftware.superiorskyblock.api.handlers.FactoriesManager", true, loader);
            Object builder = factoryClass.getMethod("createIslandBuilder").invoke(factory);
            builderClass.getMethod("setOwner", superiorPlayerClass).invoke(builder, ownerSuperior);
            builderClass.getMethod("setName", String.class).invoke(builder,
                    "SourceMinions-QA-" + Long.toUnsignedString(System.nanoTime(), 36));
            builderClass.getMethod("setSchematicName", String.class).invoke(builder, "normal");
            builderClass.getMethod("setTeamLimit", int.class).invoke(builder, 5);
            builderClass.getMethod("setRoleLimit", roleClass, int.class).invoke(builder, memberRole, 5);

            for (Object category : categories) {
                for (Object action : actions) {
                    Object privilege = getRequiredPrivilege.invoke(category, action);
                    if (privilege != null) {
                        setRolePermission.invoke(builder, privilege, memberRole);
                        String name = String.valueOf(privilegeClass.getMethod("getName").invoke(privilege));
                        requiredNames.add(name);
                        privileges.add(privilege);
                    }
                    Object flag = getRequiredFlag.invoke(category, action);
                    if (flag != null) setIslandFlag.invoke(builder, flag, true);
                }
            }

            if (!requiredNames.containsAll(java.util.Set.of("BUILD", "BREAK", "CHEST_ACCESS"))) {
                throw new IllegalStateException("SuperiorSkyblock2 default block-category config does not expose"
                        + " BUILD/BREAK/CHEST_ACCESS gates; found " + requiredNames);
            }

            gridClass.getMethod("createIsland", builderClass, org.bukkit.block.Biome.class, boolean.class)
                    .invoke(grid, builder, org.bukkit.block.Biome.PLAINS, true);

            getLogger().info("PAPER_QA_SUPERIORSKYBLOCK_ISLAND_CREATE_STARTED schematic=normal roles="
                    + requiredNames);
        } catch (Throwable error) {
            throw new IllegalStateException("Could not prepare real SuperiorSkyblock2 island-role test", error);
        }

        new org.bukkit.scheduler.BukkitRunnable() {
            private int ticks;

            @Override
            public void run() {
                Object island = null;
                try {
                    ticks++;
                    Object ownerIsland = superiorPlayerClass.getMethod("getIsland").invoke(ownerSuperior);
                    if (ownerIsland == null) {
                        if (ticks > 1200) {
                            throw new IllegalStateException("SuperiorSkyblock2 temporary island was not created within 60 seconds");
                        }
                        return;
                    }

                    UUID islandUuid = (UUID) islandClass.getMethod("getUniqueId").invoke(ownerIsland);
                    Object registeredIsland = gridClass.getMethod("getIslandByUUID", UUID.class)
                            .invoke(grid, islandUuid);
                    if (registeredIsland == null) {
                        if (ticks > 1200) {
                            island = ownerIsland;
                            throw new IllegalStateException("SuperiorSkyblock2 island owner reference appeared, but GridManager did not register it within 60 seconds");
                        }
                        // The owner wrapper is populated before the creation callback adds the
                        // island to the spatial grid. Wait for the real container registration.
                        return;
                    }
                    island = registeredIsland;

                    Class<?> dimensionClass = Class.forName(
                            "com.bgsoftware.superiorskyblock.api.world.Dimension", true, loader);
                    World islandWorld = null;
                    Object dimension = null;
                    Object dimensions = dimensionClass.getMethod("values").invoke(null);
                    if (dimensions instanceof java.util.Collection<?> collection) {
                        for (Object candidate : collection) {
                            boolean generated = Boolean.TRUE.equals(islandClass.getMethod(
                                    "wasSchematicGenerated", dimensionClass).invoke(island, candidate));
                            if (!generated) continue;
                            World candidateWorld = (World) gridClass.getMethod(
                                    "getIslandsWorld", islandClass, dimensionClass).invoke(grid, island, candidate);
                            if (candidateWorld != null) {
                                islandWorld = candidateWorld;
                                dimension = candidate;
                                break;
                            }
                        }
                    }
                    if (islandWorld == null || dimension == null) {
                        if (ticks > 1200) {
                            throw new IllegalStateException("SuperiorSkyblock2 island schematic/world was not ready within 60 seconds");
                        }
                        // Keep the newly-created island alive while schematic generation continues;
                        // the next scheduler tick resolves it again from the owner wrapper.
                        island = null;
                        return;
                    }
                    cancel();

                    islandClass.getMethod("addMember", superiorPlayerClass, roleClass)
                            .invoke(island, memberSuperior, memberRole);
                    if (Boolean.TRUE.equals(islandClass.getMethod("isMember", superiorPlayerClass)
                            .invoke(island, visitorSuperior))) {
                        throw new IllegalStateException("Visitor QA player unexpectedly became an island member");
                    }

                    Location center = (Location) islandClass.getMethod("getCenter", dimensionClass)
                            .invoke(island, dimension);
                    if (center == null) throw new IllegalStateException("SuperiorSkyblock2 island center is null");
                    if (center.getWorld() == null) center.setWorld(islandWorld);
                    if (center.getWorld() == null || !center.getWorld().equals(islandWorld)) {
                        throw new IllegalStateException("SuperiorSkyblock2 island center resolved to a different world");
                    }

                    int y = Math.max(islandWorld.getMinHeight() + 2,
                            Math.min(center.getBlockY() + 1, islandWorld.getMaxHeight() - 3));
                    Method getIslandAt = apiClass.getMethod("getIslandAt", Location.class);
                    Method isInside = islandClass.getMethod("isInside", Location.class);
                    Object expectedIslandId = islandClass.getMethod("getUniqueId").invoke(island);
                    java.util.List<Location> indexedLocations = new java.util.ArrayList<>();
                    // SuperiorSkyblock packs island lookup into a coarse grid cell derived from
                    // max-island-size * 3. A fixed +2/+5 offset may cross that cell boundary.
                    // Search the actual island footprint for positions the real API resolves.
                    for (int dx = -24; dx <= 24; dx++) {
                        for (int dz = -24; dz <= 24; dz++) {
                            Location candidate = new Location(islandWorld,
                                    center.getBlockX() + dx, y, center.getBlockZ() + dz);
                            if (!Boolean.TRUE.equals(isInside.invoke(island, candidate))) continue;
                            Object resolved = getIslandAt.invoke(null, candidate);
                            if (resolved == null) continue;
                            Object resolvedId = islandClass.getMethod("getUniqueId").invoke(resolved);
                            if (expectedIslandId.equals(resolvedId)) indexedLocations.add(candidate);
                        }
                    }
                    if (indexedLocations.size() < 2) {
                        boolean centerInside = Boolean.TRUE.equals(isInside.invoke(island, center));
                        Object centerLookup = getIslandAt.invoke(null, center);
                        boolean centerLookupMatches = centerLookup != null
                                && expectedIslandId.equals(islandClass.getMethod("getUniqueId").invoke(centerLookup));
                        boolean islandWorldRegistered = Boolean.TRUE.equals(
                                gridClass.getMethod("isIslandsWorld", World.class).invoke(grid, islandWorld));
                        throw new IllegalStateException("SuperiorSkyblock2 island grid did not expose two test positions"
                                + ": indexed=" + indexedLocations.size()
                                + ", centerInside=" + centerInside
                                + ", centerLookupMatches=" + centerLookupMatches
                                + ", gridWorld=" + islandWorldRegistered
                                + ", world=" + islandWorld.getName()
                                + ", center=" + center.getBlockX() + "," + center.getBlockY() + "," + center.getBlockZ());
                    }
                    Location workLocation = indexedLocations.get(0);
                    Location containerLocation = indexedLocations.stream()
                            .filter(candidate -> Math.abs(candidate.getBlockX() - workLocation.getBlockX())
                                            + Math.abs(candidate.getBlockZ() - workLocation.getBlockZ()) >= 3)
                            .findFirst()
                            .orElseThrow(() -> new IllegalStateException(
                                    "SuperiorSkyblock2 island grid did not expose two separated test positions"));
                    Block workBlock = workLocation.getBlock();
                    Block container = containerLocation.getBlock();
                    workBlock.setType(Material.STONE, false);
                    container.setType(Material.CHEST, false);

                    Class<?> hookClass = Class.forName(
                            "com.minesource.sourceminions.engine.SuperiorSkyblockHook", true,
                            Bukkit.getPluginManager().getPlugin("SourceMinions").getClass().getClassLoader());
                    var constructor = hookClass.getDeclaredConstructor();
                    constructor.setAccessible(true);
                    Object hook = constructor.newInstance();
                    Method canPlace = hookClass.getDeclaredMethod("canPlace", UUID.class, Block.class);
                    Method canWork = hookClass.getDeclaredMethod("canWork", UUID.class, Block.class, Material.class);
                    Method canContainer = hookClass.getDeclaredMethod("canAccessContainer", UUID.class, Block.class);
                    canPlace.setAccessible(true);
                    canWork.setAccessible(true);
                    canContainer.setAccessible(true);

                    Method hasPermission = islandClass.getMethod("hasPermission", superiorPlayerClass, privilegeClass);
                    for (Object privilege : privileges) {
                        if (!Boolean.TRUE.equals(hasPermission.invoke(island, ownerSuperior, privilege))
                                || !Boolean.TRUE.equals(hasPermission.invoke(island, memberSuperior, privilege))
                                || Boolean.TRUE.equals(hasPermission.invoke(island, visitorSuperior, privilege))) {
                            throw new IllegalStateException("SuperiorSkyblock2 native role decision did not resolve"
                                    + " to owner/member allow and visitor deny for privilege "
                                    + privilegeClass.getMethod("getName").invoke(privilege));
                        }
                    }

                    assertSuperiorRole("owner", owner.getUniqueId(), true, canPlace, canWork, canContainer,
                            workBlock, container, hook);
                    assertSuperiorRole("member", member.getUniqueId(), true, canPlace, canWork, canContainer,
                            workBlock, container, hook);
                    assertSuperiorRole("visitor", visitor.getUniqueId(), false, canPlace, canWork, canContainer,
                            workBlock, container, hook);

                    gridClass.getMethod("deleteIsland", islandClass).invoke(grid, island);
                    island = null;
                    getLogger().info("PAPER_QA_SUPERIORSKYBLOCK_ISLAND_ROLES_PASS"
                            + " owner=allow member=allow visitor=deny"
                            + " privileges=" + requiredNames + " schematic=normal world=" + islandWorld.getName());
                    success.run();
                } catch (Throwable error) {
                    cancel();
                    getLogger().severe("PAPER_QA_FAIL SuperiorSkyblock2 island role matrix: " + error);
                    error.printStackTrace();
                } finally {
                    if (island != null) {
                        try {
                            gridClass.getMethod("deleteIsland", islandClass).invoke(grid, island);
                        } catch (Throwable error) {
                            getLogger().severe("PAPER_QA_FAIL could not delete temporary SuperiorSkyblock2 island: " + error);
                            error.printStackTrace();
                        }
                    }
                }
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    private void assertSuperiorRole(String label, UUID player, boolean expected, Method canPlace, Method canWork,
            Method canContainer, Block workBlock, Block container, Object hook) throws ReflectiveOperationException {
        boolean place = Boolean.TRUE.equals(canPlace.invoke(hook, player, workBlock));
        boolean work = Boolean.TRUE.equals(canWork.invoke(hook, player, workBlock, Material.STONE));
        boolean access = Boolean.TRUE.equals(canContainer.invoke(hook, player, container));
        if (place != expected || work != expected || access != expected) {
            throw new IllegalStateException("SuperiorSkyblock2 adapter role mismatch for " + label
                    + ": place=" + place + ", work=" + work + ", container=" + access
                    + ", expected=" + expected);
        }
    }

    /**
     * Creates a real BentoBox/BSkyBlock island data record and checks owner/member/visitor
     * permissions against the production reflection adapter. The temporary island is deleted.
     */
    private void testBentoBoxIslandRoles(Player owner, int baseX, int y, int baseZ)
            throws ReflectiveOperationException {
        ClassLoader loader = Bukkit.getPluginManager().getPlugin("BentoBox").getClass().getClassLoader();
        Class<?> bentoClass = Class.forName("world.bentobox.bentobox.BentoBox", true, loader);
        Object bento = bentoClass.getMethod("getInstance").invoke(null);
        Object islandsManager = bentoClass.getMethod("getIslands").invoke(bento);
        Object iwm = bentoClass.getMethod("getIWM").invoke(bento);
        Class<?> iwmClass = Class.forName("world.bentobox.bentobox.managers.IslandWorldManager", true, loader);
        var inWorld = iwmClass.getMethod("inWorld", World.class);
        World islandWorld = Bukkit.getWorlds().stream()
                .filter(candidate -> {
                    try { return Boolean.TRUE.equals(inWorld.invoke(iwm, candidate)); }
                    catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
                }).findFirst().orElseThrow(() -> new IllegalStateException("No BentoBox game world is loaded"));
        Location center = new Location(islandWorld, baseX, Math.max(islandWorld.getMinHeight() + 5,
                Math.min(y, islandWorld.getMaxHeight() - 6)), baseZ);

        Class<?> islandsManagerClass = Class.forName(
                "world.bentobox.bentobox.managers.IslandsManager", true, loader);
        Class<?> islandClass = Class.forName(
                "world.bentobox.bentobox.database.objects.Island", true, loader);
        Object island = islandsManagerClass.getMethod("createIsland", Location.class, UUID.class)
                .invoke(islandsManager, center, owner.getUniqueId());
        if (island == null) throw new IllegalStateException("BentoBox could not create temporary QA island");
        UUID memberId = UUID.randomUUID();
        UUID visitorId = UUID.randomUUID();
        try {
            Class<?> ranksClass = Class.forName("world.bentobox.bentobox.managers.RanksManager", true, loader);
            int memberRank = ranksClass.getField("MEMBER_RANK").getInt(null);
            islandClass.getMethod("setRank", UUID.class, int.class).invoke(island, memberId, memberRank);
            Class<?> flagsClass = Class.forName("world.bentobox.bentobox.lists.Flags", true, loader);
            Class<?> flagClass = Class.forName("world.bentobox.bentobox.api.flags.Flag", true, loader);
            int requiredRank = memberRank;
            for (String flagName : new String[]{"BREAK_BLOCKS", "PLACE_BLOCKS", "CONTAINER"}) {
                Object flag = flagsClass.getField(flagName).get(null);
                islandClass.getMethod("setFlag", flagClass, int.class).invoke(island, flag, requiredRank);
            }

            Class<?> hookClass = Class.forName(
                    "com.minesource.sourceminions.engine.BentoBoxHook", true,
                    Bukkit.getPluginManager().getPlugin("SourceMinions").getClass().getClassLoader());
            var constructor = hookClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object hook = constructor.newInstance();
            var canBuild = hookClass.getDeclaredMethod("canBuild", UUID.class, Block.class);
            canBuild.setAccessible(true);
            var canContainer = hookClass.getDeclaredMethod("canAccessContainer", UUID.class, Block.class);
            canContainer.setAccessible(true);
            Block probe = islandWorld.getBlockAt(baseX + 1, center.getBlockY(), baseZ + 1);
            boolean ownerBuild = Boolean.TRUE.equals(canBuild.invoke(hook, owner.getUniqueId(), probe));
            boolean memberBuild = Boolean.TRUE.equals(canBuild.invoke(hook, memberId, probe));
            boolean visitorBuild = Boolean.TRUE.equals(canBuild.invoke(hook, visitorId, probe));
            boolean ownerContainer = Boolean.TRUE.equals(canContainer.invoke(hook, owner.getUniqueId(), probe));
            boolean memberContainer = Boolean.TRUE.equals(canContainer.invoke(hook, memberId, probe));
            boolean visitorContainer = Boolean.TRUE.equals(canContainer.invoke(hook, visitorId, probe));
            if (!ownerBuild || !memberBuild || visitorBuild || !ownerContainer || !memberContainer || visitorContainer) {
                throw new IllegalStateException("BentoBox island role matrix failed: build="
                        + ownerBuild + "/" + memberBuild + "/" + visitorBuild + " container="
                        + ownerContainer + "/" + memberContainer + "/" + visitorContainer);
            }
            getLogger().info("PAPER_QA_BENTOBOX_ISLAND_ROLES_PASS owner=allow member=allow visitor=deny"
                    + " build=true container=true world=" + islandWorld.getName());
        } finally {
            islandsManagerClass.getMethod("deleteIsland", islandClass, boolean.class, UUID.class)
                    .invoke(islandsManager, island, false, owner.getUniqueId());
        }
    }

    /**
     * Creates a real GriefPrevention claim and verifies owner, trusted builder and visitor
     * through SourceMinions' reflection adapter. The claim is removed in finally.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void testGriefPreventionClaimRoles(Player owner, World world, int baseX, int y, int baseZ)
            throws ReflectiveOperationException {
        ClassLoader loader = Bukkit.getPluginManager().getPlugin("GriefPrevention").getClass().getClassLoader();
        Class<?> gpClass = Class.forName("me.ryanhamshire.GriefPrevention.GriefPrevention", true, loader);
        Object gp = gpClass.getField("instance").get(null);
        Object dataStore = gpClass.getField("dataStore").get(gp);
        Class<?> claimClass = Class.forName("me.ryanhamshire.GriefPrevention.Claim", true, loader);
        Class<?> permissionClass = Class.forName("me.ryanhamshire.GriefPrevention.ClaimPermission", true, loader);
        Object buildPermission;
        try {
            buildPermission = Enum.valueOf((Class) permissionClass, "Build");
        } catch (IllegalArgumentException missing) {
            throw new IllegalStateException("GriefPrevention Build permission enum is unavailable", missing);
        }
        Object containerPermission;
        try {
            containerPermission = Enum.valueOf((Class) permissionClass, "Container");
        } catch (IllegalArgumentException missing) {
            containerPermission = Enum.valueOf((Class) permissionClass, "Inventory");
        }

        UUID memberId = UUID.randomUUID();
        UUID visitorId = UUID.randomUUID();
        Object result = dataStore.getClass().getMethod("createClaim",
                World.class, int.class, int.class, int.class, int.class, int.class, int.class,
                UUID.class, claimClass, Long.class, Player.class, boolean.class)
                .invoke(dataStore, world, baseX, baseX + 8, world.getMinHeight(), world.getMaxHeight() - 1,
                        baseZ, baseZ + 8, owner.getUniqueId(), null, null, owner, false);
        boolean created = result.getClass().getField("succeeded").getBoolean(result);
        Object claim = result.getClass().getField("claim").get(result);
        if (!created || claim == null) {
            throw new IllegalStateException("GriefPrevention could not create isolated QA claim at "
                    + baseX + "," + baseZ);
        }
        try {
            // GriefPrevention stores one trust level per player. Build trust
            // includes container access; setting Container afterwards would
            // overwrite and downgrade the member's Build trust.
            claimClass.getMethod("setPermission", String.class, permissionClass)
                    .invoke(claim, memberId.toString(), buildPermission);
            Class<?> hookClass = Class.forName(
                    "com.minesource.sourceminions.engine.GriefPreventionHook", true,
                    Bukkit.getPluginManager().getPlugin("SourceMinions").getClass().getClassLoader());
            var constructor = hookClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object hook = constructor.newInstance();
            var canBuild = hookClass.getDeclaredMethod("canBuild", UUID.class, Block.class);
            canBuild.setAccessible(true);
            var canContainer = hookClass.getDeclaredMethod("canAccessContainer", UUID.class, Block.class);
            canContainer.setAccessible(true);
            Block probe = world.getBlockAt(baseX + 1, y, baseZ + 1);
            boolean ownerBuild = Boolean.TRUE.equals(canBuild.invoke(hook, owner.getUniqueId(), probe));
            boolean memberBuild = Boolean.TRUE.equals(canBuild.invoke(hook, memberId, probe));
            boolean visitorBuild = Boolean.TRUE.equals(canBuild.invoke(hook, visitorId, probe));
            boolean ownerContainer = Boolean.TRUE.equals(canContainer.invoke(hook, owner.getUniqueId(), probe));
            boolean memberContainer = Boolean.TRUE.equals(canContainer.invoke(hook, memberId, probe));
            boolean visitorContainer = Boolean.TRUE.equals(canContainer.invoke(hook, visitorId, probe));
            if (!ownerBuild || !memberBuild || visitorBuild || !ownerContainer || !memberContainer || visitorContainer) {
                throw new IllegalStateException("GriefPrevention claim role matrix failed: build="
                        + ownerBuild + "/" + memberBuild + "/" + visitorBuild + " container="
                        + ownerContainer + "/" + memberContainer + "/" + visitorContainer);
            }
            getLogger().info("PAPER_QA_GRIEFPREVENTION_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny"
                    + " build=true container=true");
        } finally {
            dataStore.getClass().getMethod("deleteClaim", claimClass).invoke(dataStore, claim);
        }
    }

    /**
     * Creates a real WorldGuard protected region and checks owner/member/non-member
     * decisions through the same WorldGuard adapter used by SourceMinions.
     */
    private void testWorldGuardClaimRoles(SourceMinionsPlugin source, Player owner, World world,
                                          int baseX, int y, int baseZ) throws ReflectiveOperationException {
        ClassLoader loader = Bukkit.getPluginManager().getPlugin("WorldGuard").getClass().getClassLoader();
        Class<?> worldGuardClass = Class.forName("com.sk89q.worldguard.WorldGuard", true, loader);
        Object worldGuard = worldGuardClass.getMethod("getInstance").invoke(null);
        Object platform = worldGuardClass.getMethod("getPlatform").invoke(worldGuard);
        Object regionContainer = platform.getClass().getMethod("getRegionContainer").invoke(platform);
        Class<?> bukkitAdapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter", true, loader);
        Object adaptedWorld = bukkitAdapter.getMethod("adapt", World.class).invoke(null, world);
        Class<?> worldEditWorldClass = Class.forName("com.sk89q.worldedit.world.World", true, loader);
        Object regionManager = regionContainer.getClass().getMethod("get", worldEditWorldClass)
                .invoke(regionContainer, adaptedWorld);
        if (regionManager == null) throw new IllegalStateException("WorldGuard has no region manager for test world");
        
        Class<?> vectorClass = Class.forName("com.sk89q.worldedit.math.BlockVector3", true, loader);
        Object min = vectorClass.getMethod("at", int.class, int.class, int.class)
                .invoke(null, baseX, y - 4, baseZ);
        Object max = vectorClass.getMethod("at", int.class, int.class, int.class)
                .invoke(null, baseX + 8, y + 4, baseZ + 8);
        Class<?> regionClass = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion", true, loader);
        String regionId = "sourceminions-qa-" + UUID.randomUUID().toString().replace("-", "");
        Object region = regionClass.getConstructor(String.class, vectorClass, vectorClass)
                .newInstance(regionId, min, max);

        UUID memberId = UUID.randomUUID();
        UUID visitorId = UUID.randomUUID();
        Class<?> domainClass = Class.forName("com.sk89q.worldguard.domains.DefaultDomain", true, loader);
        Object owners = domainClass.getConstructor().newInstance();
        domainClass.getMethod("addPlayer", UUID.class).invoke(owners, owner.getUniqueId());
        Object members = domainClass.getConstructor().newInstance();
        domainClass.getMethod("addPlayer", UUID.class).invoke(members, memberId);
        regionClass.getMethod("setOwners", domainClass).invoke(region, owners);
        regionClass.getMethod("setMembers", domainClass).invoke(region, members);

        try {
            Class<?> managerClass = Class.forName(
                    "com.sk89q.worldguard.protection.managers.RegionManager", true, loader);
            managerClass.getMethod("addRegion",
                    Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion", true, loader))
                    .invoke(regionManager, region);
            Class<?> hookClass = Class.forName(
                    "com.minesource.sourceminions.engine.WorldGuardHook", true, source.getClass().getClassLoader());
            var hookConstructor = hookClass.getDeclaredConstructor();
            hookConstructor.setAccessible(true);
            Object hook = hookConstructor.newInstance();
            var canBuild = hookClass.getDeclaredMethod("canBuild", UUID.class, Block.class);
            canBuild.setAccessible(true);
            Block probe = world.getBlockAt(baseX + 1, y, baseZ + 1);
            boolean ownerAllowed = Boolean.TRUE.equals(canBuild.invoke(hook, owner.getUniqueId(), probe));
            boolean memberAllowed = Boolean.TRUE.equals(canBuild.invoke(hook, memberId, probe));
            boolean visitorAllowed = Boolean.TRUE.equals(canBuild.invoke(hook, visitorId, probe));
            if (!ownerAllowed || !memberAllowed || visitorAllowed) {
                throw new IllegalStateException("WorldGuard claim role matrix failed: owner=" + ownerAllowed
                        + " member=" + memberAllowed + " visitor=" + visitorAllowed);
            }

            var canAccessContainer = hookClass.getDeclaredMethod("canAccessContainer", UUID.class, Block.class);
            canAccessContainer.setAccessible(true);
            boolean ownerContainer = Boolean.TRUE.equals(canAccessContainer.invoke(hook, owner.getUniqueId(), probe));
            boolean memberContainer = Boolean.TRUE.equals(canAccessContainer.invoke(hook, memberId, probe));
            boolean visitorContainer = Boolean.TRUE.equals(canAccessContainer.invoke(hook, visitorId, probe));
            if (!ownerContainer || !memberContainer || visitorContainer) {
                throw new IllegalStateException("WorldGuard CHEST_ACCESS did not inherit BUILD permissions: owner="
                        + ownerContainer + " member=" + memberContainer + " visitor=" + visitorContainer);
            }

            // An explicit CHEST_ACCESS DENY must still override the BUILD inheritance.
            Class<?> flagClass = Class.forName("com.sk89q.worldguard.protection.flags.Flag", true, loader);
            Class<?> stateClass = Class.forName(
                    "com.sk89q.worldguard.protection.flags.StateFlag$State", true, loader);
            Class<?> flagsClass = Class.forName("com.sk89q.worldguard.protection.flags.Flags", true, loader);
            Object chestAccessFlag = flagsClass.getField("CHEST_ACCESS").get(null);
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object denyState = Enum.valueOf((Class) stateClass, "DENY");
            var setFlag = regionClass.getMethod("setFlag", flagClass, Object.class);
            setFlag.invoke(region, chestAccessFlag, denyState);
            boolean explicitlyDenied = !Boolean.TRUE.equals(
                    canAccessContainer.invoke(hook, owner.getUniqueId(), probe))
                    && !Boolean.TRUE.equals(canAccessContainer.invoke(hook, memberId, probe));
            setFlag.invoke(region, new Object[]{chestAccessFlag, null});
            boolean restoredAfterFlagRemoval = Boolean.TRUE.equals(
                    canAccessContainer.invoke(hook, owner.getUniqueId(), probe));
            if (!explicitlyDenied || !restoredAfterFlagRemoval) {
                throw new IllegalStateException("WorldGuard explicit CHEST_ACCESS DENY override failed: denied="
                        + explicitlyDenied + " restored=" + restoredAfterFlagRemoval);
            }

            getLogger().info("PAPER_QA_WORLDGUARD_CHEST_ACCESS_PASS default-build-fallback=true explicit-deny=true");
            getLogger().info("PAPER_QA_WORLDGUARD_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny region=" + regionId);
        } finally {
            Class.forName("com.sk89q.worldguard.protection.managers.RegionManager", true, loader)
                    .getMethod("removeRegion", String.class).invoke(regionManager, regionId);
        }
    }

    /** Calls each installed real adapter directly, then compares the facade with their conjunction. */
    private boolean invokeContainerPolicy(SourceMinionsPlugin source, String hookName, java.util.UUID owner,
                                          Block block) throws ReflectiveOperationException {
        Class<?> hookClass = Class.forName(
                "com.minesource.sourceminions.engine." + hookName, true, source.getClass().getClassLoader());
        var constructor = hookClass.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object hook = constructor.newInstance();
        var method = hookClass.getDeclaredMethod("canAccessContainer", java.util.UUID.class, Block.class);
        method.setAccessible(true);
        return Boolean.TRUE.equals(method.invoke(hook, owner, block));
    }

    private void testProtection(SourceMinionsPlugin source, Minion minion) throws ReflectiveOperationException {
        Player owner = Bukkit.getPlayer(minion.owner);
        World world = source.minions().world(minion);
        if (owner == null || world == null) throw new IllegalStateException("Protection test owner/world unavailable");
        Block workBlock = world.getBlockAt(minion.x, minion.y, minion.z);
        Block container = world.getBlockAt(minion.x + 32, minion.y, minion.z);
        String[][] fixtures = {
                {"WorldGuard", "com.sk89q.worldguard.bukkit.WorldGuardPlugin", "denyBuild", "denyBuild", "denyChest"},
                {"GriefPrevention", "me.ryanhamshire.GriefPrevention.GriefPrevention", "denyBuild", "denyBuild", "denyContainer"},
                {"BentoBox", "world.bentobox.bentobox.BentoBox", "denyPlace", "denyBreak", "denyContainer"},
                {"SuperiorSkyblock2", "com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI", "denyBuild", "denyBreak", "denyChest"},
                {"Lands", "me.angeschossen.lands.api.LandsIntegration", "denyPlace", "denyBreak", "denyContainer"}
        };

        for (String[] fixture : fixtures) {
            String pluginName = fixture[0];
            String apiClass = fixture[1];
            org.bukkit.plugin.Plugin dependency = Bukkit.getPluginManager().getPlugin(pluginName);
            if (dependency == null || !dependency.isEnabled()) {
                throw new IllegalStateException(pluginName + " API contract fixture is not enabled");
            }
            source.protection().reload();
            minion.invalidate();
            if (!source.protection().canBuild(owner, workBlock)
                    || !source.protection().canWork(minion)
                    || !source.protection().canAccessContainer(minion, container)) {
                throw new IllegalStateException(pluginName + " allow-path API contract failed");
            }

            setStaticBoolean(pluginName, apiClass, fixture[2], true);
            if (source.protection().canBuild(owner, workBlock)) {
                throw new IllegalStateException(pluginName + " build/place denial was not enforced");
            }
            setStaticBoolean(pluginName, apiClass, fixture[2], false);

            setStaticBoolean(pluginName, apiClass, fixture[3], true);
            minion.invalidate();
            if (source.protection().canWork(minion)) {
                throw new IllegalStateException(pluginName + " work-area denial was not enforced");
            }
            setStaticBoolean(pluginName, apiClass, fixture[3], false);

            setStaticBoolean(pluginName, apiClass, fixture[4], true);
            if (source.protection().canAccessContainer(minion, container)) {
                throw new IllegalStateException(pluginName + " container denial was not enforced");
            }
            setStaticBoolean(pluginName, apiClass, fixture[4], false);

            source.protection().reload();
            minion.invalidate();
            if (!source.protection().canBuild(owner, workBlock)
                    || !source.protection().canWork(minion)
                    || !source.protection().canAccessContainer(minion, container)) {
                throw new IllegalStateException(pluginName + " permission recovery after reset failed");
            }
            getLogger().info("PAPER_QA_PROTECTION_ADAPTER_PASS plugin=" + pluginName
                    + " build-allow-deny=true work-allow-deny=true container-allow-deny=true");
        }

        testLandsOfflineOwner(source, minion, owner, workBlock, container);

        ProtectionService.IslandLookup island = source.protection().islandAt(
                new Location(world, minion.x, minion.y, minion.z));
        if (island.failed() || island.key() == null || !island.key().startsWith("bentobox:")) {
            throw new IllegalStateException("BentoBox island identity lookup contract failed: " + island);
        }
        getLogger().info("PAPER_QA_PROTECTION_PASS adapters=5 island-lookup=true fail-closed-contracts=true");
    }

    private void testLandsOfflineOwner(SourceMinionsPlugin source, Minion minion, Player owner,
            Block workBlock, Block container) throws ReflectiveOperationException {
        String apiClass = "me.angeschossen.lands.api.LandsIntegration";
        setStaticBoolean("Lands", apiClass, "offlineOwner", true);
        try {
            source.protection().reload();
            minion.invalidate();
            if (!source.protection().canBuild(owner, workBlock)
                    || !source.protection().canWork(minion)
                    || !source.protection().canAccessContainer(minion, container)) {
                throw new IllegalStateException("Lands UUID fallback rejected an allowed offline owner");
            }

            setStaticBoolean("Lands", apiClass, "denyPlace", true);
            source.protection().reload();
            minion.invalidate();
            if (source.protection().canBuild(owner, workBlock)) {
                throw new IllegalStateException("Lands UUID fallback ignored offline BLOCK_PLACE denial");
            }
            setStaticBoolean("Lands", apiClass, "denyPlace", false);

            setStaticBoolean("Lands", apiClass, "denyBreak", true);
            source.protection().reload();
            minion.invalidate();
            if (source.protection().canWork(minion)) {
                throw new IllegalStateException("Lands UUID fallback ignored offline BLOCK_BREAK denial");
            }
            setStaticBoolean("Lands", apiClass, "denyBreak", false);

            setStaticBoolean("Lands", apiClass, "denyContainer", true);
            source.protection().reload();
            if (source.protection().canAccessContainer(minion, container)) {
                throw new IllegalStateException("Lands UUID fallback ignored offline INTERACT_CONTAINER denial");
            }
            getLogger().info("PAPER_QA_LANDS_OFFLINE_OWNER_PASS allow-deny=true uuid-fallback=true");
        } finally {
            setStaticBoolean("Lands", apiClass, "denyPlace", false);
            setStaticBoolean("Lands", apiClass, "denyBreak", false);
            setStaticBoolean("Lands", apiClass, "denyContainer", false);
            setStaticBoolean("Lands", apiClass, "offlineOwner", false);
            source.protection().reload();
            minion.invalidate();
        }
    }

    private static void setStaticBoolean(String pluginName, String className, String fieldName, boolean value)
            throws ReflectiveOperationException {
        org.bukkit.plugin.Plugin dependency = Bukkit.getPluginManager().getPlugin(pluginName);
        if (dependency == null || !dependency.isEnabled()) {
            throw new IllegalStateException(pluginName + " is not enabled");
        }
        Class<?> api = Class.forName(className, true, dependency.getClass().getClassLoader());
        java.lang.reflect.Field field = api.getField(fieldName);
        field.setBoolean(null, value);
    }


    private void testLogistics(SourceMinionsPlugin source, Minion minion) {
        Player owner = Bukkit.getPlayer(minion.owner);
        if (owner == null) throw new IllegalStateException("Test owner must be online for the container-link interaction");
        World world = source.minions().world(minion);
        if (world == null) throw new IllegalStateException("Minion world is unavailable");
        int x = minion.x + 32;
        int y = minion.y;
        int z = minion.z;
        Block chestBlock = world.getBlockAt(x, y, z);
        chestBlock.setType(Material.CHEST, false);
        if (!(chestBlock.getState() instanceof Container)) {
            throw new IllegalStateException("Could not create linked chest test fixture");
        }

        source.menus().startLinking(owner, minion.id);
        PlayerInteractEvent linkEvent = new PlayerInteractEvent(owner, Action.RIGHT_CLICK_BLOCK,
                new ItemStack(Material.AIR), chestBlock, BlockFace.UP, EquipmentSlot.HAND);
        new MinionListener(source).onInteract(linkEvent);
        Destination destination = minion.dest;
        if (destination.type != Destination.Type.CONTAINER || destination.cx != x
                || destination.cy != y || destination.cz != z || !world.getUID().equals(destination.containerWorld)) {
            throw new IllegalStateException("Container-link interaction did not persist the expected destination");
        }

        clearVault(minion);
        if (minion.vault.addMaterial(Material.COBBLESTONE, 100) != 0
                || minion.vault.addMaterial(Material.DIAMOND, 20) != 0) {
            throw new IllegalStateException("Could not seed logistics source vault");
        }
        destination.whitelist = false;
        destination.filter.clear();
        destination.filter.add(Material.DIAMOND);
        int first = source.logistics().transfer(minion, 50);
        Inventory inventory = ((Container) chestBlock.getState()).getInventory();
        if (first != 50 || count(inventory, Material.COBBLESTONE) != 50
                || count(inventory, Material.DIAMOND) != 0
                || minion.vault.count(Material.COBBLESTONE) != 50
                || minion.vault.count(Material.DIAMOND) != 20) {
            throw new IllegalStateException("Blacklist/budget transfer was not transactional");
        }

        destination.whitelist = true;
        destination.filter.clear();
        destination.filter.add(Material.COBBLESTONE);
        int second = source.logistics().transfer(minion, 50);
        inventory = ((Container) chestBlock.getState()).getInventory();
        if (second != 50 || count(inventory, Material.COBBLESTONE) != 100
                || count(inventory, Material.DIAMOND) != 0
                || minion.vault.count(Material.COBBLESTONE) != 0
                || minion.vault.count(Material.DIAMOND) != 20) {
            throw new IllegalStateException("Whitelist transfer moved a disallowed material or lost items");
        }

        if (minion.vault.addMaterial(Material.COBBLESTONE, 30) != 0) {
            throw new IllegalStateException("Could not seed unloaded-container test");
        }
        int unloadedX = x + 2000;
        int unloadedZ = z + 2000;
        int unloadedCx = unloadedX >> 4;
        int unloadedCz = unloadedZ >> 4;
        if (world.isChunkLoaded(unloadedCx, unloadedCz)) {
            throw new IllegalStateException("Unloaded-container fixture unexpectedly started loaded");
        }
        destination.cx = unloadedX;
        destination.cz = unloadedZ;
        int blocked = source.logistics().transfer(minion, 30);
        if (blocked != 0 || world.isChunkLoaded(unloadedCx, unloadedCz)
                || minion.vault.count(Material.COBBLESTONE) != 30) {
            throw new IllegalStateException("Logistics forced an unloaded chunk load or changed source contents");
        }
        destination.cx = x;
        destination.cz = z;
        int resumed = source.logistics().transfer(minion, 30);
        Inventory resumedInventory = ((Container) world.getBlockAt(x, y, z).getState()).getInventory();
        if (resumed != 30 || count(resumedInventory, Material.COBBLESTONE) != 130
                || minion.vault.count(Material.COBBLESTONE) != 0
                || minion.vault.count(Material.DIAMOND) != 20) {
            throw new IllegalStateException("Container transfer did not resume safely after restoring a loaded destination");
        }

        world.getBlockAt(x, y, z).setType(Material.AIR, false);
        destination.type = Destination.Type.NONE;
        destination.containerWorld = null;
        destination.filter.clear();
        destination.whitelist = false;
        clearVault(minion);
        if (minion.vault.addMaterial(Material.COBBLESTONE, 256) != 0) {
            throw new IllegalStateException("Could not restore sale fixture after logistics test");
        }
        source.store().markDirty(minion.owner);
        getLogger().info("PAPER_QA_LOGISTICS_PASS link-event=true blacklist=true whitelist=true budget=true unloaded-chunk-no-load=true loaded-destination-resume=true");
    }

    private static void clearVault(Minion minion) {
        for (int i = 0; i < minion.vault.size(); i++) minion.vault.set(i, null);
    }

    private static long count(Inventory inventory, Material material) {
        long amount = 0;
        for (ItemStack item : inventory.getContents()) {
            if (item != null && item.getType() == material) amount += item.getAmount();
        }
        return amount;
    }
}
