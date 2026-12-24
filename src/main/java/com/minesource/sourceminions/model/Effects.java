package com.minesource.sourceminions.model;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Bonus bundle shared by fuels, upgrades and specializations. Everything that
 * can modify a minion is expressed with this record and summed in ONE place
 * (BonusCalculator), which is what prevents double counting.
 * Fractions: 0.25 = +25%.
 */
public record Effects(double speed, double outputChance, int storageSlots, double fuelSaving,
                      double xp, double wasteReduction, boolean autoSmelt, boolean compact,
                      boolean autoDeposit, double rareMult) {

    public static final Effects NONE = new Effects(0, 0, 0, 0, 0, 0, false, false, false, 1.0);

    public static Effects parse(ConfigurationSection s) {
        if (s == null) {
            return NONE;
        }
        return new Effects(
                s.getDouble("speed", 0),
                s.getDouble("output-chance", 0),
                s.getInt("storage-slots", 0),
                s.getDouble("fuel-saving", 0),
                s.getDouble("xp", 0),
                s.getDouble("waste-reduction", 0),
                s.getBoolean("auto-smelt", false),
                s.getBoolean("compact", false),
                s.getBoolean("auto-deposit", false),
                s.getDouble("rare-mult", 1.0));
    }

    public Effects plus(Effects o) {
        return new Effects(speed + o.speed, outputChance + o.outputChance, storageSlots + o.storageSlots,
                fuelSaving + o.fuelSaving, xp + o.xp, wasteReduction + o.wasteReduction,
                autoSmelt || o.autoSmelt, compact || o.compact, autoDeposit || o.autoDeposit,
                rareMult * o.rareMult);
    }
}
