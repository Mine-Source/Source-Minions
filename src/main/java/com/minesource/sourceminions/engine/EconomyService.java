package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.ConfigFiles;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Optional, reflection-based Vault bridge. SourceMinions has no compile-time or runtime hard
 * dependency on Vault; sale is a single deposit transaction and storage is cleared only on success.
 */
public final class EconomyService {

    public enum Status { OK, DISABLED, UNAVAILABLE, NO_ACCESS, NOTHING, PAYOUT_LIMIT, FAILED }

    public record SaleResult(Status status, int items, double gross, double tax, double net) {
        static SaleResult of(Status status) {
            return new SaleResult(status, 0, 0, 0, 0);
        }
    }

    private final SourceMinionsPlugin plugin;
    private final Map<Material, BigDecimal> prices = new LinkedHashMap<>();
    private BigDecimal defaultMultiplier = BigDecimal.ONE;
    private final Map<String, BigDecimal> profileMultipliers = new LinkedHashMap<>();
    private final Map<String, BigDecimal> typeMultipliers = new LinkedHashMap<>();
    private boolean enabled;
    private BigDecimal taxPercent = BigDecimal.ZERO;
    private BigDecimal maxPayout = new BigDecimal("1000000");
    private boolean autoSellEnabled;
    private long autoSellIntervalMs = 60_000L;
    private int autoSellMinFillPercent = 80;
    private boolean providerWarningLogged;
    private EconomyProvider cachedProvider;
    private long providerCheckedAt;
    private boolean ledgerEnabled = true;
    private final ThreadPoolExecutor ledgerWriter;
    private final AtomicBoolean ledgerWarningLogged = new AtomicBoolean();
    private final EconomyJournal journal;

    public EconomyService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
        this.journal = new EconomyJournal(plugin.getDataFolder().toPath().resolve("data"));
        this.ledgerWriter = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(2048), task -> {
                    Thread thread = new Thread(task, "SourceMinions-EconomyLedger");
                    thread.setDaemon(false);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    public static void validate(SourceMinionsPlugin plugin) {
        YamlConfiguration yaml = ConfigFiles.load(plugin, "economy.yml");
        ConfigurationSection ledger = yaml.getConfigurationSection("ledger");
        if (yaml.contains("ledger") && ledger == null) {
            throw new IllegalArgumentException("economy.yml: ledger must be a section");
        }
        if (ledger != null && ledger.contains("enabled") && !(ledger.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("economy.yml: ledger.enabled must be true or false");
        }
        if (yaml.contains("enabled") && !(yaml.get("enabled") instanceof Boolean)) {
            throw new IllegalArgumentException("economy.yml: enabled must be true or false");
        }
        if (yaml.contains("tax-percent") && !(yaml.get("tax-percent") instanceof Number)) {
            throw new IllegalArgumentException("economy.yml: tax-percent must be a number");
        }
        double tax = yaml.getDouble("tax-percent", 0);
        if (!Double.isFinite(tax) || tax < 0 || tax > 100) {
            throw new IllegalArgumentException("economy.yml: tax-percent must be between 0 and 100");
        }
        if (yaml.contains("max-payout-per-sale") && !(yaml.get("max-payout-per-sale") instanceof Number)) {
            throw new IllegalArgumentException("economy.yml: max-payout-per-sale must be a number");
        }
        double max = yaml.getDouble("max-payout-per-sale", 1_000_000);
        if (!Double.isFinite(max) || max <= 0) {
            throw new IllegalArgumentException("economy.yml: max-payout-per-sale must be finite and greater than 0");
        }
        if (yaml.contains("prices") && yaml.getConfigurationSection("prices") == null) {
            throw new IllegalArgumentException("economy.yml: prices must be a section");
        }
        ConfigurationSection autoSell = yaml.getConfigurationSection("auto-sell");
        if (yaml.contains("auto-sell") && autoSell == null) {
            throw new IllegalArgumentException("economy.yml: auto-sell must be a section");
        }
        if (autoSell != null) {
            if (autoSell.contains("enabled") && !(autoSell.get("enabled") instanceof Boolean)) {
                throw new IllegalArgumentException("economy.yml: auto-sell.enabled must be true or false");
            }
            integerSetting(autoSell, "interval-seconds", 1, 86400, "economy.yml: auto-sell.interval-seconds");
            integerSetting(autoSell, "min-fill-percent", 0, 100, "economy.yml: auto-sell.min-fill-percent");
        }
        ConfigurationSection multipliers = yaml.getConfigurationSection("multipliers");
        if (yaml.contains("multipliers") && multipliers == null) {
            throw new IllegalArgumentException("economy.yml: multipliers must be a section");
        }
        if (multipliers != null) {
            if (multipliers.contains("default")) {
                Object raw = multipliers.get("default");
                if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                        || number.doubleValue() < 0.01 || number.doubleValue() > 100.0) {
                    throw new IllegalArgumentException("economy.yml: multipliers.default must be between 0.01 and 100");
                }
            }
            for (String key : java.util.List.of("profiles", "types")) {
                if (multipliers.contains(key) && multipliers.getConfigurationSection(key) == null) {
                    throw new IllegalArgumentException("economy.yml: multipliers." + key + " must be a section");
                }
            }
            validateMultiplierSection(multipliers.getConfigurationSection("profiles"),
                    "economy.yml: multipliers.profiles", false);
            validateMultiplierSection(multipliers.getConfigurationSection("types"),
                    "economy.yml: multipliers.types", true);
        }
        ConfigurationSection section = yaml.getConfigurationSection("prices");
        Set<Material> seenMaterials = new HashSet<>();
        if (section != null) {
            for (String key : section.getKeys(false)) {
                Material material = Items.material(key, null);
                Object raw = section.get(key);
                if (material == null || material.isAir() || !seenMaterials.add(material)
                        || !(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                        || number.doubleValue() <= 0) {
                    throw new IllegalArgumentException("economy.yml: prices." + key + " must be a valid material with a finite price greater than 0");
                }
            }
        }
    }

    public void reload() {
        validate(plugin);
        YamlConfiguration yaml = ConfigFiles.load(plugin, "economy.yml");
        Map<Material, BigDecimal> next = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection("prices");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                Material material = Items.material(key, null);
                if (material != null) next.put(material, BigDecimal.valueOf(section.getDouble(key)));
            }
        }
        enabled = yaml.getBoolean("enabled", false);
        ledgerEnabled = yaml.getBoolean("ledger.enabled", true);
        taxPercent = BigDecimal.valueOf(yaml.getDouble("tax-percent", 0));
        maxPayout = BigDecimal.valueOf(yaml.getDouble("max-payout-per-sale", 1_000_000));
        autoSellEnabled = yaml.getBoolean("auto-sell.enabled", false);
        autoSellIntervalMs = yaml.getLong("auto-sell.interval-seconds", 60) * 1000L;
        autoSellMinFillPercent = yaml.getInt("auto-sell.min-fill-percent", 80);
        defaultMultiplier = BigDecimal.valueOf(yaml.getDouble("multipliers.default", 1.0));
        profileMultipliers.clear();
        typeMultipliers.clear();
        ConfigurationSection profileSection = yaml.getConfigurationSection("multipliers.profiles");
        if (profileSection != null) {
            for (String key : profileSection.getKeys(false)) {
                profileMultipliers.put(key.toUpperCase(java.util.Locale.ROOT),
                        BigDecimal.valueOf(profileSection.getDouble(key)));
            }
        }
        ConfigurationSection typeSection = yaml.getConfigurationSection("multipliers.types");
        if (typeSection != null) {
            for (String key : typeSection.getKeys(false)) {
                typeMultipliers.put(key.toLowerCase(java.util.Locale.ROOT),
                        BigDecimal.valueOf(typeSection.getDouble(key)));
            }
        }
        prices.clear();
        prices.putAll(next);
        // Vault providers may be replaced or re-registered while the plugin stays enabled.
        // Never keep a service object from the previous economy configuration/reload.
        cachedProvider = null;
        providerCheckedAt = 0L;
        providerWarningLogged = false;
    }

    public boolean enabled() {
        return enabled;
    }

    /** True while a Vault sale has an unresolved durable outcome for this minion. */
    public boolean hasPendingSale(Minion minion) {
        return journal.isLocked(minion);
    }

    public SaleResult sell(Player seller, Minion minion) {
        if (!enabled) return SaleResult.of(Status.DISABLED);
        if (!plugin.minions().can(seller, minion, com.minesource.sourceminions.manager.MinionManager.Access.OWNER)) {
            return SaleResult.of(Status.NO_ACCESS);
        }
        return sellVault(minion);
    }

    /** Live automatic sale; the interval and fill threshold keep provider calls bounded. */
    public void tryAutoSell(Minion minion, long now) {
        if (!enabled || !autoSellEnabled || now - minion.lastAutoSellAt < autoSellIntervalMs
                || minion.vault.fillRatio() * 100.0 < autoSellMinFillPercent) {
            return;
        }
        minion.lastAutoSellAt = now;
        sellVault(minion);
    }

    private SaleResult sellVault(Minion minion) {
        Map<Integer, SoldStack> soldSlots = new LinkedHashMap<>();
        BigDecimal gross = BigDecimal.ZERO;
        int itemCount = 0;
        for (int slot = 0; slot < minion.vault.size(); slot++) {
            ItemStack stack = minion.vault.get(slot);
            if (Items.isEmpty(stack) || stack.hasItemMeta()) continue;
            BigDecimal unit = prices.get(stack.getType());
            if (unit == null) continue;
            gross = gross.add(unit.multiply(BigDecimal.valueOf(stack.getAmount())));
            soldSlots.put(slot, new SoldStack(stack.getType(), stack.getAmount()));
            itemCount += stack.getAmount();
        }
        if (soldSlots.isEmpty()) return SaleResult.of(Status.NOTHING);
        BigDecimal multiplier = defaultMultiplier
                .multiply(profileMultipliers.getOrDefault(minion.profile.name(), BigDecimal.ONE))
                .multiply(typeMultipliers.getOrDefault(minion.typeId.toLowerCase(java.util.Locale.ROOT), BigDecimal.ONE));
        gross = gross.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
        EconomyProvider provider = provider();
        if (provider == null) return SaleResult.of(Status.UNAVAILABLE);

        BigDecimal tax = gross.multiply(taxPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal net = gross.subtract(tax).setScale(2, RoundingMode.HALF_UP);
        if (net.signum() <= 0 || net.compareTo(maxPayout) > 0 || !Double.isFinite(net.doubleValue())) {
            return SaleResult.of(Status.PAYOUT_LIMIT);
        }

        // Vault has no idempotency key. Persist a durable marker before the external
        // deposit; if the process dies in the ambiguous window, this minion is locked
        // rather than allowing the same contents to be paid twice.
        if (journal.isLocked(minion)) {
            plugin.getLogger().severe("Minion " + minion.id
                    + " has an unresolved economy marker; refusing another sale until manually reconciled.");
            return SaleResult.of(Status.FAILED);
        }
        try {
            journal.begin(minion, net.toPlainString(), itemCount);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not durably prepare economy sale; no payment was attempted.", ex);
            return SaleResult.of(Status.FAILED);
        }

        boolean deposited;
        try {
            deposited = provider.deposit(Bukkit.getOfflinePlayer(minion.owner), net.doubleValue());
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (!providerWarningLogged) {
                providerWarningLogged = true;
                plugin.getLogger().log(Level.WARNING,
                        "Vault economy result is ambiguous; sale marker retained and minion locked for reconciliation.", ex);
            }
            return SaleResult.of(Status.FAILED);
        }
        if (!deposited) {
            try {
                journal.complete(minion);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Provider rejected sale but its journal marker could not be cleared.", ex);
            }
            return SaleResult.of(Status.FAILED);
        }

        // Verify every slot before mutating any of them. If a provider callback changed the vault
        // during deposit, retain the complete contents rather than partially clearing the sale.
        for (Map.Entry<Integer, SoldStack> entry : soldSlots.entrySet()) {
            ItemStack current = minion.vault.get(entry.getKey());
            if (current == null || current.getType() != entry.getValue().material()
                    || current.getAmount() != entry.getValue().amount()
                    || current.hasItemMeta() || !prices.containsKey(current.getType())) {
                plugin.getLogger().severe("Minion vault changed during economy sale for " + minion.id
                        + "; payout was made but no vault slots were cleared. Manual reconciliation is required.");
                minion.log("sell-reconciliation-required");
                plugin.store().markDirty(minion.owner);
                return SaleResult.of(Status.FAILED);
            }
        }
        for (Integer slot : soldSlots.keySet()) {
            minion.vault.set(slot, null);
        }
        minion.log("sell:items=" + itemCount + ":gross=" + gross.toPlainString()
                + ":tax=" + tax.toPlainString() + ":multiplier=" + multiplier.toPlainString()
                + ":net=" + net.toPlainString());
        try {
            // Clear the durable marker only after the cleared vault snapshot itself is
            // fsynced. If this write fails, the marker remains and prevents a duplicate.
            plugin.store().saveDurablyNow(minion.owner);
            journal.complete(minion);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE,
                    "Vault paid but durable player save/journal completion failed for minion " + minion.id
                            + "; the sale is locked for manual reconciliation.", ex);
            return SaleResult.of(Status.FAILED);
        }
        if (ledgerEnabled) {
            String record = System.currentTimeMillis() + "," + minion.id + "," + minion.owner + ","
                    + itemCount + "," + gross.toPlainString() + "," + tax.toPlainString() + ","
                    + multiplier.toPlainString() + "," + net.toPlainString() + "\n";
            try {
                ledgerWriter.execute(() -> appendLedger(record));
            } catch (RejectedExecutionException ex) {
                warnLedger("Economy ledger queue is full; sale remains recorded in minion history.", ex);
            }
        }
        return new SaleResult(Status.OK, itemCount, gross.doubleValue(), tax.doubleValue(), net.doubleValue());
    }

    /**
     * Drains the bounded audit queue before the plugin's player-data store is shut down.
     * The ledger is best-effort and is not an atomic transaction with Vault or player data.
     */
    public void shutdown() {
        ledgerWriter.shutdown();
        try {
            if (!ledgerWriter.awaitTermination(5, TimeUnit.SECONDS)) {
                int abandoned = ledgerWriter.shutdownNow().size();
                plugin.getLogger().severe("Economy ledger shutdown timed out; " + abandoned
                        + " queued audit records were not written.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            ledgerWriter.shutdownNow();
            plugin.getLogger().warning("Interrupted while draining the economy ledger.");
        }
    }

    private void appendLedger(String record) {
        Path file = plugin.getDataFolder().toPath().resolve("data").resolve("economy-transactions.csv");
        try {
            Files.createDirectories(file.getParent());
            boolean writeHeader = !Files.exists(file) || Files.size(file) == 0;
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
                if (writeHeader) writeLedgerBytes(channel,
                        "timestamp_ms,minion_id,owner_uuid,item_count,gross,tax,multiplier,net\n");
                writeLedgerBytes(channel, record);
                channel.force(false);
            }
        } catch (IOException | RuntimeException ex) {
            warnLedger("Could not append data/economy-transactions.csv; per-minion sale history remains available.", ex);
        }
    }

    private static void writeLedgerBytes(FileChannel channel, String value) throws IOException {
        ByteBuffer buffer = StandardCharsets.UTF_8.encode(value);
        while (buffer.hasRemaining()) channel.write(buffer);
    }

    private void warnLedger(String message, Throwable error) {
        if (ledgerWarningLogged.compareAndSet(false, true)) {
            plugin.getLogger().log(Level.WARNING, message, error);
        }
    }

    private record SoldStack(Material material, int amount) { }

    private static void validateMultiplierSection(ConfigurationSection section, String path, boolean typeIds) {
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            Object raw = section.get(key);
            if (typeIds && !key.matches("[a-z0-9][a-z0-9_-]{0,63}")) {
                throw new IllegalArgumentException(path + "." + key + " has an invalid minion type ID");
            }
            if (!typeIds) {
                try {
                    com.minesource.sourceminions.model.AutomationProfile.valueOf(key.toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException(path + "." + key + " is not a known automation profile");
                }
            }
            if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                    || number.doubleValue() < 0.01 || number.doubleValue() > 100.0) {
                throw new IllegalArgumentException(path + "." + key + " must be between 0.01 and 100");
            }
        }
    }

    private static void integerSetting(ConfigurationSection section, String key,
                                        int min, int max, String path) {
        if (!section.contains(key)) return;
        Object raw = section.get(key);
        if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                || number.doubleValue() != number.intValue()
                || number.intValue() < min || number.intValue() > max) {
            throw new IllegalArgumentException(path + " must be a whole number between " + min + " and " + max);
        }
    }

    private EconomyProvider provider() {
        long now = System.currentTimeMillis();
        if (now - providerCheckedAt < 30_000L) return cachedProvider;
        providerCheckedAt = now;
        cachedProvider = null;
        Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
        if (vault == null || !vault.isEnabled()) return null;
        try {
            ClassLoader loader = vault.getClass().getClassLoader();
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy", true, loader);
            @SuppressWarnings({"rawtypes", "unchecked"})
            RegisteredServiceProvider<?> registration = Bukkit.getServicesManager()
                    .getRegistration((Class) economyClass);
            if (registration == null || registration.getProvider() == null) return null;
            Object service = registration.getProvider();
            Class<?> responseClass = Class.forName("net.milkbowl.vault.economy.EconomyResponse", true, loader);
            Method deposit = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            Method success = responseClass.getMethod("transactionSuccess");
            cachedProvider = (player, amount) -> {
                Object response = deposit.invoke(service, player, amount);
                return response != null && Boolean.TRUE.equals(success.invoke(response));
            };
            return cachedProvider;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            if (!providerWarningLogged) {
                providerWarningLogged = true;
                plugin.getLogger().log(Level.WARNING,
                        "Vault is present but no compatible economy provider could be accessed; selling is disabled.", ex);
            }
            return null;
        }
    }

    @FunctionalInterface
    private interface EconomyProvider {
        boolean deposit(OfflinePlayer player, double amount) throws ReflectiveOperationException;
    }
}
