package me.d3fault.tierlist.util;

import org.bukkit.ChatColor;

public final class Text {
    private Text() { }

    public static String color(String text) { return ChatColor.translateAlternateColorCodes('&', text); }

    /** Gold, silver and bronze for the top three. */
    public static String position(int position) {
        String code = position == 1 ? "&6&l" : position == 2 ? "&f&l" : position == 3 ? "&c&l" : "&7";
        return color(code + "#" + position);
    }

    public static String json(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n") + "\"";
    }
}
