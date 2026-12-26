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
    private boolean enabled;
    private BigDecimal taxPercent = BigDecimal.ZERO;
    private BigDecimal maxPayout = new BigDecimal("1000000");
    private boolean providerWarningLogged;

    public EconomyService(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public static void validate(SourceMinionsPlugin plugin) {
        YamlConfiguration yaml = ConfigFiles.load(plugin, "economy.yml");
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
        taxPercent = BigDecimal.valueOf(yaml.getDouble("tax-percent", 0));
        maxPayout = BigDecimal.valueOf(yaml.getDouble("max-payout-per-sale", 1_000_000));
        prices.clear();
        prices.putAll(next);
    }

    public boolean enabled() {
        return enabled;
    }

    public SaleResult sell(Player seller, Minion minion) {
        if (!enabled) return SaleResult.of(Status.DISABLED);
        if (!plugin.minions().can(seller, minion, com.minesource.sourceminions.manager.MinionManager.Access.OWNER)) {
            return SaleResult.of(Status.NO_ACCESS);
        }
        EconomyProvider provider = provider();
        if (provider == null) return SaleResult.of(Status.UNAVAILABLE);

        Map<Integer, Integer> soldSlots = new LinkedHashMap<>();
        BigDecimal gross = BigDecimal.ZERO;
        int itemCount = 0;
        for (int slot = 0; slot < minion.vault.size(); slot++) {
            ItemStack stack = minion.vault.get(slot);
            if (Items.isEmpty(stack) || stack.hasItemMeta()) continue;
            BigDecimal unit = prices.get(stack.getType());
            if (unit == null) continue;
            gross = gross.add(unit.multiply(BigDecimal.valueOf(stack.getAmount())));
            soldSlots.put(slot, stack.getAmount());
            itemCount += stack.getAmount();
        }
        if (soldSlots.isEmpty()) return SaleResult.of(Status.NOTHING);

        BigDecimal tax = gross.multiply(taxPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal net = gross.subtract(tax).setScale(2, RoundingMode.HALF_UP);
        if (net.signum() <= 0 || net.compareTo(maxPayout) > 0 || !Double.isFinite(net.doubleValue())) {
            return SaleResult.of(Status.PAYOUT_LIMIT);
        }

        boolean deposited;
        try {
            deposited = provider.deposit(Bukkit.getOfflinePlayer(minion.owner), net.doubleValue());
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (!providerWarningLogged) {
                providerWarningLogged = true;
                plugin.getLogger().log(Level.WARNING, "Vault economy transaction failed; minion items were kept.", ex);
            }
            return SaleResult.of(Status.FAILED);
        }
        if (!deposited) {
            return SaleResult.of(Status.FAILED);
        }

        // The deposit succeeded. Only now clear the exact priced slots from the vault.
        for (Map.Entry<Integer, Integer> entry : soldSlots.entrySet()) {
            ItemStack current = minion.vault.get(entry.getKey());
            if (current != null && current.getAmount() == entry.getValue()) {
                minion.vault.set(entry.getKey(), null);
            } else {
                // No event can interleave this synchronous operation; keep a defensive guard.
                plugin.getLogger().severe("Minion vault changed during economy sale for " + minion.id
                        + "; payout was made but a slot no longer matched.");
                return SaleResult.of(Status.FAILED);
            }
        }
        minion.log("sell:items=" + itemCount + ":gross=" + gross.toPlainString()
                + ":tax=" + tax.toPlainString() + ":net=" + net.toPlainString());
        plugin.store().markDirty(minion.owner);
        return new SaleResult(Status.OK, itemCount, gross.doubleValue(), tax.doubleValue(), net.doubleValue());
    }

    private EconomyProvider provider() {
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
            return (player, amount) -> {
                Object response = deposit.invoke(service, player, amount);
                return response != null && Boolean.TRUE.equals(success.invoke(response));
            };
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
