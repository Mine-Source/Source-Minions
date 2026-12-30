package com.minesource.sourceminions.qa;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.engine.ProtectionService;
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

public final class PaperQaPlugin extends JavaPlugin implements Listener {

    private int itemSpawnsAllowedBeforeCancel = -1;
    private int itemSpawnEventsSeen;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("paperqa").setExecutor((sender, command, label, args) -> {
            if (args.length != 2) {
                sender.sendMessage("Usage: /paperqa <chunk|logistics|protection|dropfailure|pickupunloaded|deletefailure|benchmark|durable> <minion-uuid>");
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
                    case "chunk" -> testChunkLifecycle(source, minion);
                    case "logistics" -> testLogistics(source, minion);
                    case "protection" -> testProtection(source, minion);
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

    private void testScaleBenchmark(SourceMinionsPlugin source, Minion fixture) {
        Player owner = Bukkit.getPlayer(fixture.owner);
        World world = source.minions().world(fixture);
        if (owner == null || world == null) throw new IllegalStateException("Benchmark owner/world unavailable");
        java.util.List<Minion> created = new java.util.ArrayList<>();
        java.util.List<int[]> ticketChunks = new java.util.ArrayList<>();
        final int count = 512;
        final int columns = 16;
        final int rows = count / columns;
        final int baseX = 128;
        final int baseZ = 128;
        final int y = 90;
        final int[] checkpoints = {128, 256, 512};
        final long[] placementMs = new long[checkpoints.length];
        final long[] heapUsedMb = new long[checkpoints.length];
        PermissionAttachment bypass = owner.addAttachment(this);
        bypass.setPermission("sourceminions.bypass.limit", true);
        long started = System.nanoTime();
        try {
            int minCx = (baseX - 2) >> 4;
            int maxCx = (baseX + (columns - 1) * 6 + 2) >> 4;
            int minCz = (baseZ - 2) >> 4;
            int maxCz = (baseZ + (rows - 1) * 6 + 2) >> 4;
            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cz = minCz; cz <= maxCz; cz++) {
                    world.addPluginChunkTicket(cx, cz, this);
                    world.loadChunk(cx, cz);
                    ticketChunks.add(new int[]{cx, cz});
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
                boolean clean = true;
                for (Minion benchmarkMinion : created) {
                    if (!source.minions().delete(benchmarkMinion, false)) clean = false;
                }
                for (int[] chunk : ticketChunks) world.removePluginChunkTicket(chunk[0], chunk[1], this);
                bypass.remove();
                if (producing < count || !clean) {
                    getLogger().severe("PAPER_QA_FAIL scale benchmark: placed=" + created.size()
                            + " producing=" + producing + " cleanup=" + clean);
                    return;
                }
                source.store().markDirty(owner.getUniqueId());
                getLogger().info("PAPER_QA_BENCHMARK_PASS placed=" + count + " producing=" + producing
                        + " placement-ms-128=" + placementMs[0] + " placement-ms-256=" + placementMs[1]
                        + " placement-ms-512=" + placementMs[2] + " heap-used-mb-128=" + heapUsedMb[0]
                        + " heap-used-mb-256=" + heapUsedMb[1] + " heap-used-mb-512=" + heapUsedMb[2]
                        + " cleanup=true");
            }, 20L * 60L);
        } catch (Throwable error) {
            for (Minion benchmarkMinion : created) source.minions().delete(benchmarkMinion, false);
            for (int[] chunk : ticketChunks) world.removePluginChunkTicket(chunk[0], chunk[1], this);
            bypass.remove();
            getLogger().severe("PAPER_QA_FAIL scale benchmark: " + error);
            error.printStackTrace();
        }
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

        // Keep the fixture well outside Paper's always-loaded spawn region. The previous
        // 9,9 chunk can be retained by spawn chunk policy on some Paper configurations.
        final int x = 1599;
        final int z = 1599;
        final int y = 90;
        final int centerCx = x >> 4;
        final int centerCz = z >> 4;
        final int unloadedCx = centerCx + 1;
        final int unloadedCz = centerCz + 1;
        org.bukkit.Location originalLocation = owner.getLocation().clone();
        PermissionAttachment bypass = owner.addAttachment(this);
        bypass.setPermission("sourceminions.bypass.limit", true);
        Minion candidate = null;
        try {
            // Keep the test chunks outside the player's view distance; otherwise the
            // server immediately reloads them after the unload request.
            owner.teleport(new org.bukkit.Location(world, 4096.5, 120.0, 4096.5));
            for (int cx = centerCx; cx <= unloadedCx; cx++) {
                for (int cz = centerCz; cz <= unloadedCz; cz++) world.loadChunk(cx, cz);
            }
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
                throw new IllegalStateException("Could not place chunk-boundary pickup fixture: " + placed);
            }
            candidate = source.minions().at(target);
            if (candidate == null || !candidate.placed) {
                throw new IllegalStateException("Chunk-boundary pickup fixture was not indexed");
            }
            long originalMask = candidate.placedMask;

            // The work area straddles chunks (9,9) and (10,10). Remove all plugin tickets
            // for the diagonal chunk, then request an asynchronous Paper/Bukkit unload.
            final Minion testMinion = candidate;
            Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
            for (org.bukkit.plugin.Plugin ticketOwner
                    : new java.util.HashSet<>(world.getPluginChunkTickets(unloadedCx, unloadedCz))) {
                world.removePluginChunkTicket(unloadedCx, unloadedCz, ticketOwner);
            }
            boolean requested = world.unloadChunkRequest(unloadedCx, unloadedCz);
            // unloadChunk returns false when the chunk was already unloaded by the asynchronous
            // request. The authoritative postcondition is isChunkLoaded; do not call getChunkAt
            // for diagnostics because that would synchronously reload the chunk under test.
            boolean unloadCall = world.unloadChunk(unloadedCx, unloadedCz, true);
            // Paper processes unload requests asynchronously. Do not interpret the
            // immediate post-request state as failure; verify after the next scheduler window.
            getLogger().info("PAPER_QA_PICKUP_UNLOAD_REQUEST requested=" + requested
                    + " unloadCall=" + unloadCall
                    + " forceLoaded=" + world.isChunkForceLoaded(unloadedCx, unloadedCz)
                    + " pluginTickets=" + world.getPluginChunkTickets(unloadedCx, unloadedCz).size());

            final long unloadDeadline = System.currentTimeMillis() + 15000L;
            final Runnable[] verifyUnload = new Runnable[1];
            verifyUnload[0] = () -> {
                if (world.isChunkLoaded(unloadedCx, unloadedCz)
                        && System.currentTimeMillis() < unloadDeadline) {
                    Bukkit.getScheduler().runTaskLater(this, verifyUnload[0], 5L);
                    return;
                }
                try {
                    if (world.isChunkLoaded(unloadedCx, unloadedCz)) {
                        throw new IllegalStateException("Diagonal work-area chunk remained loaded 15s after unload request"
                                + " forceLoaded=" + world.isChunkForceLoaded(unloadedCx, unloadedCz)
                                + " pluginTickets=" + world.getPluginChunkTickets(unloadedCx, unloadedCz).size());
                    }
                    com.minesource.sourceminions.manager.MinionManager.PickupResult result =
                            source.minions().pickup(owner, testMinion);
                    if (result != com.minesource.sourceminions.manager.MinionManager.PickupResult.AREA_UNLOADED) {
                        throw new IllegalStateException("Pickup did not reject an unloaded work area: " + result);
                    }
                    if (!testMinion.placed || testMinion.placedMask != originalMask
                            || source.minions().get(testMinion.id) != testMinion
                            || world.isChunkLoaded(unloadedCx, unloadedCz)) {
                        throw new IllegalStateException("Failed pickup changed/indexed minion state or forced a chunk load");
                    }

                    world.loadChunk(unloadedCx, unloadedCz);
                    if (!source.minions().delete(testMinion, false)) {
                        throw new IllegalStateException("Could not clean up chunk-boundary pickup fixture");
                    }
                    world.getBlockAt(x, y - 1, z).setType(Material.AIR, false);
                    source.store().markDirty(owner.getUniqueId());
                    getLogger().info("PAPER_QA_PICKUP_UNLOADED_PASS result=AREA_UNLOADED indexed=true mask-preserved=true no-forced-load=true");
                } catch (Throwable error) {
                    getLogger().severe("PAPER_QA_FAIL pickup unloaded-area test: " + error);
                    error.printStackTrace();
                } finally {
                    if (testMinion.placed) {
                        world.loadChunk(unloadedCx, unloadedCz);
                        source.minions().delete(testMinion, false);
                    }
                    bypass.remove();
                    owner.teleport(originalLocation);
                }
            };
            Bukkit.getScheduler().runTaskLater(this, verifyUnload[0], 5L);
            } catch (Throwable error) {
                getLogger().severe("PAPER_QA_FAIL pickup unload request: " + error);
                error.printStackTrace();
                bypass.remove();
                owner.teleport(originalLocation);
            }
            }, 20L);
        } catch (Throwable error) {
            if (candidate != null && candidate.placed) {
                world.loadChunk(unloadedCx, unloadedCz);
                source.minions().delete(candidate, false);
            }
            bypass.remove();
            owner.teleport(originalLocation);
            throw new IllegalStateException("Could not stage unloaded-area pickup test", error);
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

        ProtectionService.IslandLookup island = source.protection().islandAt(
                new Location(world, minion.x, minion.y, minion.z));
        if (island.failed() || island.key() == null || !island.key().startsWith("bentobox:")) {
            throw new IllegalStateException("BentoBox island identity lookup contract failed: " + island);
        }
        getLogger().info("PAPER_QA_PROTECTION_PASS adapters=5 island-lookup=true fail-closed-contracts=true");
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
