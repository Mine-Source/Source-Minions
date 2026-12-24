package com.minesource.sourceminions.model;

public enum Specialization {
    NONE, SPEED, PRODUCTION, EFFICIENCY, STORAGE, SPECIAL;

    public static Specialization parse(String s) {
        if (s == null) {
            return NONE;
        }
        try {
            return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return NONE;
        }
    }
}
