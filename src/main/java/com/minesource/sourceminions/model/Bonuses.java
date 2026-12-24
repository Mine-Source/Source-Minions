package com.minesource.sourceminions.model;

/** Final, clamped numbers used by the engine. Produced only by BonusCalculator. */
public record Bonuses(double speedMult, double outputChance, int extraSlots, double fuelUse, double xpMult,
                      double wasteReduction, boolean autoSmelt, boolean compact, boolean autoDeposit,
                      double rareMult, int depositThreshold, boolean selective) {
}
