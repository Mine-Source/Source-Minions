package com.minesource.sourceminions.qa;

import com.minesource.sourceminions.SourceMinionsPlugin;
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
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;

public final class PaperQaPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        getCommand("paperqa").setExecutor((sender, command, label, args) -> {
            if (args.length != 2) {
                sender.sendMessage("Usage: /paperqa <chunk|logistics|durable> <minion-uuid>");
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
                    case "durable" -> {
                        int written = source.store().flushDirty();
                        getLogger().info("PAPER_QA_DURABLE_SAVED files=" + written);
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
        // Remove the non-persistent visual entity first; it is recreated by ChunkLoadEvent.
        source.stands().despawn(minion);
        // Natural test-world mobs can keep an otherwise idle chunk ticking; remove only
        // non-player entities from this isolated QA chunk before requesting its unload.
        for (org.bukkit.entity.Entity entity : world.getChunkAt(cx, cz).getEntities()) {
            if (!(entity instanceof Player)) entity.remove();
        }
        if (world.isChunkForceLoaded(cx, cz)) world.setChunkForceLoaded(cx, cz, false);
        world.unloadChunk(cx, cz, true);
        if (world.isChunkLoaded(cx, cz)) world.unloadChunkRequest(cx, cz);
        // Bukkit schedules the physical unload; inspect the result on a later server tick.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                if (world.isChunkLoaded(cx, cz)) {
                    String players = world.getPlayers().stream()
                            .map(player -> player.getName() + "@" + (player.getLocation().getBlockX() >> 4)
                                    + "," + (player.getLocation().getBlockZ() >> 4))
                            .collect(java.util.stream.Collectors.joining(";"));
                    String entities = java.util.Arrays.stream(world.getChunkAt(cx, cz).getEntities())
                            .map(entity -> entity.getType().name()).collect(java.util.stream.Collectors.joining(";"));
                    throw new IllegalStateException("Minion chunk remained loaded after scheduled unload "
                            + cx + "," + cz + " forceLoaded=" + world.isChunkForceLoaded(cx, cz)
                            + " entities=" + entities + " players=" + players);
                }
                if (!minion.parked || minion.status != MinionStatus.UNLOADED) {
                    throw new IllegalStateException("Minion did not park as UNLOADED after ChunkUnloadEvent: " + minion.status);
                }
                getLogger().info("PAPER_QA_CHUNK_UNLOADED parked=true status=" + minion.status);
                world.loadChunk(cx, cz);
                if (!world.isChunkLoaded(cx, cz)) {
                    throw new IllegalStateException("Could not reload minion chunk " + cx + "," + cz);
                }
                getLogger().info("PAPER_QA_CHUNK_RELOADED loaded=true");
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (minion.parked || minion.stats.totalProduced <= producedBefore
                            || minion.status != MinionStatus.WORKING) {
                        getLogger().severe("PAPER_QA_FAIL chunk reload did not resume work: parked="
                                + minion.parked + " status=" + minion.status + " produced="
                                + minion.stats.totalProduced + " before=" + producedBefore);
                        return;
                    }
                    getLogger().info("PAPER_QA_CHUNK_WORK_RESUMED status=" + minion.status
                            + " produced=" + minion.stats.totalProduced);
                }, 20L * 28L);
            } catch (Throwable error) {
                getLogger().severe("PAPER_QA_FAIL chunk lifecycle: " + error);
                error.printStackTrace();
            }
        }, 10L);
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
        owner.teleport(new Location(world, minion.x + 256.5, minion.y + 2, minion.z + 256.5));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                int cx = x >> 4;
                int cz = z >> 4;
                if (world.isChunkLoaded(cx, cz)) {
                    for (org.bukkit.entity.Entity entity : world.getChunkAt(cx, cz).getEntities()) {
                        if (!(entity instanceof Player)) entity.remove();
                    }
                    world.unloadChunk(cx, cz, true);
                }
                if (world.isChunkLoaded(cx, cz)) {
                    throw new IllegalStateException("Container chunk remained loaded after player moved away");
                }
                int blocked = source.logistics().transfer(minion, 30);
                if (blocked != 0 || world.isChunkLoaded(cx, cz)
                        || minion.vault.count(Material.COBBLESTONE) != 30) {
                    throw new IllegalStateException("Logistics forced an unloaded chunk load or changed source contents");
                }
                world.loadChunk(cx, cz);
                if (!world.isChunkLoaded(cx, cz)) throw new IllegalStateException("Could not reload linked-container chunk");
                int resumed = source.logistics().transfer(minion, 30);
                Inventory resumedInventory = ((Container) world.getBlockAt(x, y, z).getState()).getInventory();
                if (resumed != 30 || count(resumedInventory, Material.COBBLESTONE) != 130
                        || minion.vault.count(Material.COBBLESTONE) != 0
                        || minion.vault.count(Material.DIAMOND) != 20) {
                    throw new IllegalStateException("Container transfer did not resume safely after chunk reload");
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
                owner.teleport(new Location(world, minion.x + 0.5, minion.y + 1, minion.z + 0.5));
                getLogger().info("PAPER_QA_LOGISTICS_PASS link-event=true blacklist=true whitelist=true budget=true unloaded-chunk-no-load=true reload=true");
            } catch (Throwable error) {
                getLogger().severe("PAPER_QA_FAIL logistics: " + error);
                error.printStackTrace();
            }
        }, 40L);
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
