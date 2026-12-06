package me.d3fault.settings;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.entity.Player;

/** The only class that touches PlaceholderAPI, so the plugin runs without it. */
final class Papi {
    private Papi() { }

    static String apply(Player player, String text) {
        return PlaceholderAPI.setPlaceholders(player, text);
    }
}
