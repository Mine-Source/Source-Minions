package com.minesource.sourceminions.model;

/** Production category. Each one has its own behaviour class in the behavior package. */
public enum Category {
    MINING, FARMING, FORAGING, ANIMAL, COMBAT, FISHING;

    public static Category parse(String s, Category def) {
        if (s == null) {
            return def;
        }
        try {
            return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return def;
        }
    }
}
