package me.d3fault.settings;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Stops players typing the command of a console-backed switch, and points them to /settings. */
final class Guard implements Listener {
    private final SettingsPlugin plugin;

    Guard(SettingsPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Cfg cfg = plugin.cfg();
        if (!cfg.intercept || plugin.owned().isEmpty()) return;
        Player player = e.getPlayer();
        if (player.hasPermission("d3faultsettings.bypass")) return;
        String raw = e.getMessage();
        if (raw.length() < 2) return;
        String[] words = raw.substring(1).trim().toLowerCase(Locale.ROOT).split("\\s+");
        String self = player.getName().toLowerCase(Locale.ROOT);
        List<String> kept = new ArrayList<>();
        for (int i = 0; i < words.length; i++) {
            String word = i == 0 ? Menus.bare(words[0]) : words[i];
            if (i > 0 && word.equals(self)) continue;
            kept.add(word);
        }
        Toggle toggle = plugin.owned().get(String.join(" ", kept));
        if (toggle == null) return;
        e.setCancelled(true);
        Menus menus = plugin.menus();
        menus.say(player, menus.names(cfg.message("command-owned").replace("%command%", raw), player, toggle));
        menus.deny(player);
    }
}
