package com.just4usmp.settings.listener;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.config.SettingsConfig;
import com.just4usmp.settings.util.TextUtil;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;

public final class CommandInterceptListener implements Listener {

    private final Just4USettingsPlugin plugin;

    public CommandInterceptListener(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        SettingsConfig cfg = plugin.settings();
        if (cfg.ownedCommands().isEmpty()) {
            return;
        }
        String raw = event.getMessage().trim();
        if (!raw.startsWith("/")) {
            return;
        }
        String label = raw.substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (cfg.ownedCommands().contains(label)) {
            event.setCancelled(true);
            String msg = cfg.message("command-owned", "&#FF2121Use &f/settings&#FF2121 for that&f.")
                    .replace("%command%", "/" + label);
            event.getPlayer().sendMessage(TextUtil.component(cfg.prefix() + msg));
        }
    }
}
