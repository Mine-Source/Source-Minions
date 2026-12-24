package com.minesource.sourceminions.util;

import org.bukkit.ChatColor;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small text helpers: colours, placeholders, number and duration formatting. */
public final class Text {

    private static final Pattern HEX = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private Text() {
    }

    /** Translates '&' codes and &#RRGGBB hex colours. Works on Spigot and Paper. */
    public static String color(String s) {
        if (s == null) {
            return "";
        }
        Matcher m = HEX.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            StringBuilder r = new StringBuilder("\u00a7x");
            for (char c : m.group(1).toCharArray()) {
                r.append('\u00a7').append(c);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r.toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    /** Replaces {key} placeholders. kv = key1, value1, key2, value2... */
    public static String fill(String s, String... kv) {
        if (s == null || kv == null) {
            return s == null ? "" : s;
        }
        for (int i = 0; i + 1 < kv.length; i += 2) {
            s = s.replace("{" + kv[i] + "}", kv[i + 1] == null ? "" : kv[i + 1]);
        }
        return s;
    }

    /** "RAW_IRON" -> "Raw Iron". */
    public static String nice(String enumName) {
        if (enumName == null || enumName.isEmpty()) {
            return "";
        }
        String[] parts = enumName.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    public static String num(long n) {
        return String.format(Locale.US, "%,d", n);
    }

    public static String dec(double d) {
        return String.format(Locale.US, "%.1f", d);
    }

    /** Fraction (0.15) -> "+15%" / "-10%". */
    public static String signedPct(double fraction) {
        double v = fraction * 100.0;
        String s = Math.abs(v - Math.rint(v)) < 0.05 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.US, "%.1f", v);
        return (v >= 0 ? "+" : "") + s + "%";
    }

    public static String pct(double fraction) {
        return String.format(Locale.US, "%.0f%%", fraction * 100.0);
    }

    /** Human duration, at most two units. Negative = infinite. */
    public static String duration(long ms) {
        if (ms < 0) {
            return "\u221e";
        }
        long s = ms / 1000;
        long d = s / 86400;
        long h = (s % 86400) / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (d > 0) {
            return d + "d " + h + "h";
        }
        if (h > 0) {
            return h + "h " + m + "m";
        }
        if (m > 0) {
            return m + "m " + sec + "s";
        }
        return sec + "s";
    }

    /** Text progress bar, e.g. [||||||....]. */
    public static String bar(double fraction, int width, String on, String off) {
        double f = Math.max(0, Math.min(1, fraction));
        int filled = (int) Math.round(f * width);
        StringBuilder sb = new StringBuilder();
        sb.append(on);
        for (int i = 0; i < width; i++) {
            if (i == filled) {
                sb.append(off);
            }
            sb.append('|');
        }
        return sb.toString();
    }
}
