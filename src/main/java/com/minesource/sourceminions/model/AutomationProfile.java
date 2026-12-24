package com.minesource.sourceminions.model;

public enum AutomationProfile {
    BALANCED, MAX_PRODUCTION, FUEL_SAVER, STORAGE_PRIORITY, SELECTIVE;

    public static AutomationProfile parse(String s) {
        if (s == null) {
            return BALANCED;
        }
        try {
            return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return BALANCED;
        }
    }

    public AutomationProfile next() {
        AutomationProfile[] v = values();
        return v[(ordinal() + 1) % v.length];
    }
}
