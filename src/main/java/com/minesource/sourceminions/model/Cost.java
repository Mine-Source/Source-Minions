package com.minesource.sourceminions.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/** An item price: material and amount. */
public record Cost(Material material, int amount) {

    /** Parses "MATERIAL:amount". Returns null when invalid. */
    public static Cost parse(String s) {
        if (s == null) {
            return null;
        }
        String[] p = s.trim().split(":");
        Material m = Material.matchMaterial(p[0].trim());
        if (m == null) {
            return null;
        }
        int a = 1;
        if (p.length > 1) {
            try {
                a = Math.max(1, Integer.parseInt(p[1].trim()));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return new Cost(m, a);
    }

    public static List<Cost> parseAll(List<String> list) {
        List<Cost> out = new ArrayList<>();
        if (list != null) {
            for (String s : list) {
                Cost c = parse(s);
                if (c != null) {
                    out.add(c);
                }
            }
        }
        return out;
    }
}
