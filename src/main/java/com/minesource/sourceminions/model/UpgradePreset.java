package com.minesource.sourceminions.model;

import java.util.List;

/** A named, reusable combination of upgrade item IDs defined by the server owner. */
public record UpgradePreset(String id, String name, List<String> upgrades) {
    public UpgradePreset {
        upgrades = List.copyOf(upgrades);
    }
}
