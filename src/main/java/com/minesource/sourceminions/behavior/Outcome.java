package com.minesource.sourceminions.behavior;

/** Result of one minion action. */
public enum Outcome {
    /** A resource was produced (block broken / mob defeated / fish caught). */
    PRODUCED,
    /** Preparation step done (block placed / mob spawned). */
    SETUP,
    /** No room for the next harvest. */
    STORAGE_FULL,
    /** No usable spot in the work area. */
    AREA_BLOCKED,
    /** A category requirement is missing (soil, liquid, ...). */
    MISSING_REQUIREMENT,
    /** Entity could not be spawned (cancelled by another plugin or no space). */
    ENTITY_LIMIT;

    public boolean worked() {
        return this == PRODUCED || this == SETUP;
    }
}
