package com.minesource.sourceminions.engine;

import com.minesource.sourceminions.SourceMinionsPlugin;
import com.minesource.sourceminions.config.Settings;
import com.minesource.sourceminions.model.AutomationProfile;
import com.minesource.sourceminions.model.Bonuses;
import com.minesource.sourceminions.model.Effects;
import com.minesource.sourceminions.model.FuelDef;
import com.minesource.sourceminions.model.Minion;
import com.minesource.sourceminions.model.ProfileDef;
import com.minesource.sourceminions.model.SpecDef;
import com.minesource.sourceminions.model.Specialization;
import com.minesource.sourceminions.model.StorageDef;
import com.minesource.sourceminions.model.TypeDef;
import com.minesource.sourceminions.model.UpgradeDef;

/**
 * The ONLY place where fuel, upgrades, specialization, profile and level are combined.
 * Results are cached inside the minion and invalidated explicitly (Minion.invalidate()).
 */
public final class BonusCalculator {

    private final SourceMinionsPlugin plugin;

    public BonusCalculator(SourceMinionsPlugin plugin) {
        this.plugin = plugin;
    }

    public Bonuses get(Minion m, boolean withFuel) {
        Bonuses b = withFuel ? m.bonusWith : m.bonusWithout;
        if (b == null) {
            b = compute(m, withFuel);
            if (withFuel) {
                m.bonusWith = b;
            } else {
                m.bonusWithout = b;
            }
        }
        return b;
    }

    /** Bonuses as they are right now (fuel included only while it is active). */
    public Bonuses current(Minion m) {
        return get(m, fuelActive(m));
    }

    public boolean fuelActive(Minion m) {
        FuelDef f = plugin.items().fuel(m.fuelId);
        return f != null && (f.permanent() || m.fuelRemainingMs > 0);
    }

    private Bonuses compute(Minion m, boolean withFuel) {
        Settings s = plugin.settings();
        Effects base = Effects.NONE;
        for (String u : m.upgrades) {
            UpgradeDef d = plugin.items().upgrade(u);
            if (d != null) {
                base = base.plus(d.effects());
            }
        }
        if (m.spec != Specialization.NONE) {
            SpecDef sd = s.specs.get(m.spec);
            if (sd != null) {
                base = base.plus(sd.effects());
            }
        }
        // storage never depends on fuel, otherwise capacity would change when fuel runs out
        int extraSlots = base.storageSlots();
        StorageDef chest = m.storageId == null ? null : s.storages.get(m.storageId);
        if (chest != null) {
            extraSlots += chest.slots();
        }
        Effects e = base;
        if (withFuel) {
            FuelDef f = plugin.items().fuel(m.fuelId);
            if (f != null && (f.permanent() || m.fuelRemainingMs > 0)) {
                e = e.plus(f.effects());
            }
        }
        ProfileDef p = s.profiles.get(m.profile);
        int level = plugin.progression().level(m.xp);
        double speedPct = clamp(e.speed() + level * s.levelSpeedBonus, s.minSpeedBonus, s.maxSpeedBonus);
        double speedMult = Math.max(0.1, (1.0 + speedPct) * p.speed());
        double output = clamp(e.outputChance() + p.outputChance(), 0, s.maxOutputChance);
        double fuelUse = clamp((1.0 - e.fuelSaving()) * p.fuelUse(), 0.1, 3.0);
        double xp = Math.max(0.0, 1.0 + e.xp());
        double waste = clamp(e.wasteReduction(), 0, 0.9);
        boolean deposit = e.autoDeposit() || m.profile == AutomationProfile.STORAGE_PRIORITY;
        return new Bonuses(speedMult, output, Math.max(0, extraSlots), fuelUse, xp, waste, e.autoSmelt(), e.compact(),
                deposit, clamp(e.rareMult(), 0.1, 10.0), p.depositThreshold(), p.selective());
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Milliseconds between two actions. */
    public long delayMs(Minion m, TypeDef t, Bonuses b) {
        double sec = Math.max(plugin.settings().minDelaySeconds, t.delaySeconds(m.tier) / b.speedMult());
        return Math.max(200L, (long) (sec * 1000.0));
    }

    /** Duration of one full harvest cycle (place+break, or one catch). */
    public long cycleMs(Minion m, TypeDef t, Bonuses b) {
        return delayMs(m, t, b) * t.actionsPerCycle;
    }

    /** Total storage slots of a minion (tier + upgrades + specialization + chest). Fuel never counts. */
    public int capacity(Minion m, TypeDef t) {
        return t.slots(m.tier) + get(m, false).extraSlots();
    }

    /** Expected items per hour (all resources). Used by the stats menu and fill-time estimate. */
    public double itemsPerHour(Minion m, TypeDef t, Bonuses b) {
        long cycle = cycleMs(m, t, b);
        double cyclesPerHour = 3_600_000.0 / cycle;
        return cyclesPerHour * plugin.production().avgAmount(m, t, b) * (1.0 + b.outputChance());
    }
}
