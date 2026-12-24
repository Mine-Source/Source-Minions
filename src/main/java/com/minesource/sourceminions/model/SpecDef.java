package com.minesource.sourceminions.model;

import java.util.List;

public record SpecDef(Effects effects, int minTier, long cooldownMs, List<Cost> cost) {
}
