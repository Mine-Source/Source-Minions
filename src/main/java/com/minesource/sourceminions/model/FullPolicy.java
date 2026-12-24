package com.minesource.sourceminions.model;

/** What a minion does when it has no room for a new resource. */
public enum FullPolicy {
    STOP, DISCARD, DROP;

    public static FullPolicy parse(String s, FullPolicy def) {
        if (s == null) {
            return def;
        }
        try {
            return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return def;
        }
    }

    public FullPolicy next() {
        FullPolicy[] v = values();
        return v[(ordinal() + 1) % v.length];
    }
}
