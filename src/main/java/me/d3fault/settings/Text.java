package me.d3fault.settings;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Colors: &amp; codes, &amp;#RRGGBB hex, and conversion to JSON text for dialogs. */
final class Text {
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final String[] NAMES = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
            "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
            "yellow", "white"};
    private static final int[] RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
            0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    private Text() { }

    static String color(String text) {
        if (text == null) return "";
        Matcher m = HEX.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(hex(m.group(1))));
        }
        m.appendTail(out);
        return ChatColor.translateAlternateColorCodes('&', out.toString());
    }

    static String strip(String colored) {
        return ChatColor.stripColor(color(colored));
    }

    /** Hex colors need 1.16. Older servers get the closest of the 16 classic colors. */
    private static String hex(String rrggbb) {
        if (Version.atLeast(16, 0)) {
            StringBuilder sb = new StringBuilder("§x");
            for (char c : rrggbb.toCharArray()) sb.append('§').append(c);
            return sb.toString();
        }
        int value = Integer.parseInt(rrggbb, 16);
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < RGB.length; i++) {
            long dr = ((value >> 16) & 255) - ((RGB[i] >> 16) & 255);
            long dg = ((value >> 8) & 255) - ((RGB[i] >> 8) & 255);
            long db = (value & 255) - (RGB[i] & 255);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return "§" + Integer.toHexString(best);
    }

    /** A JSON/SNBT string literal. */
    static String quote(String text) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    /** Turns text that already holds section-sign colors into a JSON text component. */
    static String component(String colored) {
        List<String> parts = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        String color = null;
        boolean bold = false, italic = false, underlined = false, strike = false, obfuscated = false;
        for (int i = 0; i < colored.length(); i++) {
            char c = colored.charAt(i);
            if (c != '§' || i + 1 >= colored.length()) {
                buffer.append(c);
                continue;
            }
            char code = Character.toLowerCase(colored.charAt(++i));
            if (buffer.length() > 0) {
                parts.add(part(buffer.toString(), color, bold, italic, underlined, strike, obfuscated));
                buffer.setLength(0);
            }
            if (code == 'x' && i + 12 < colored.length() + 0 && isHexRun(colored, i + 1)) {
                StringBuilder hex = new StringBuilder("#");
                for (int k = 0; k < 6; k++) hex.append(colored.charAt(i + 2 + k * 2));
                color = hex.toString();
                bold = italic = underlined = strike = obfuscated = false;
                i += 12;
            } else if (code == 'l') bold = true;
            else if (code == 'o') italic = true;
            else if (code == 'n') underlined = true;
            else if (code == 'm') strike = true;
            else if (code == 'k') obfuscated = true;
            else if (code == 'r') {
                color = null;
                bold = italic = underlined = strike = obfuscated = false;
            } else {
                int index = Character.digit(code, 16);
                if (index >= 0) {
                    color = NAMES[index];
                    bold = italic = underlined = strike = obfuscated = false;
                }
            }
        }
        if (buffer.length() > 0) {
            parts.add(part(buffer.toString(), color, bold, italic, underlined, strike, obfuscated));
        }
        if (parts.isEmpty()) return "{\"text\":\"\"}";
        return parts.size() == 1 ? parts.get(0) : "[" + String.join(",", parts) + "]";
    }

    /** True when text at index holds six pairs of section sign and hex digit. */
    private static boolean isHexRun(String s, int index) {
        if (index + 12 > s.length()) return false;
        for (int k = 0; k < 6; k++) {
            if (s.charAt(index + k * 2) != '§' || Character.digit(s.charAt(index + k * 2 + 1), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    private static String part(String text, String color, boolean bold, boolean italic, boolean underlined,
                               boolean strike, boolean obfuscated) {
        StringBuilder sb = new StringBuilder("{\"text\":").append(quote(text));
        if (color != null) sb.append(",\"color\":\"").append(color).append('"');
        if (bold) sb.append(",\"bold\":true");
        if (italic) sb.append(",\"italic\":true");
        if (underlined) sb.append(",\"underlined\":true");
        if (strike) sb.append(",\"strikethrough\":true");
        if (obfuscated) sb.append(",\"obfuscated\":true");
        return sb.append('}').toString();
    }

    /** An item or block picture inside text, 1.21.9 and newer. sprite example: item/oak_sign */
    static String sprite(String sprite) {
        String id = sprite.contains(":") ? sprite : "minecraft:" + sprite;
        String atlas = id.contains(":block/") ? "minecraft:blocks" : "minecraft:items";
        return "{\"type\":\"object\",\"object\":\"atlas\",\"atlas\":\"" + atlas + "\",\"sprite\":" + quote(id) + "}";
    }
}
