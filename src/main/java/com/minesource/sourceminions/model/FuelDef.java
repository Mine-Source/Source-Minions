package com.minesource.sourceminions.model;

import org.bukkit.Material;

public record FuelDef(String id, String name, Material material, long durationMs, boolean permanent, Effects effects) {
}
