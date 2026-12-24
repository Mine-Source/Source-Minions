package com.minesource.sourceminions.model;

/** Current working state (and, when not working, the reason for inactivity). */
public enum MinionStatus {
    NEW,
    WORKING,
    PAUSED,
    STORAGE_FULL,
    AREA_BLOCKED,
    MISSING_REQUIREMENT,
    ENTITY_LIMIT,
    OWNER_OFFLINE,
    UNLOADED,
    THROTTLED,
    IN_ITEM
}
