package me.d3fault.tierlist.util;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.tier.Tier;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public final class Notifier {
    private final TierPlugin plugin;
    private Toast toast;

    public Notifier(TierPlugin plugin) { this.plugin = plugin; }

    public void tierUp(Player player, Tier tier) {
        Settings s = plugin.settings();
        FileConfiguration c = plugin.getConfig();
        String colored = s.colored(tier);
        if (c.getBoolean("notifications.sound", true)) {
            Compat.sound(player, c.getString("sounds.tier-up.modern"), c.getString("sounds.tier-up.legacy"));
        }
        if (c.getBoolean("notifications.chat", true)) player.sendMessage(s.prefixed("tier-chat", "tier", colored));
        if (c.getBoolean("notifications.title", true)) {
            Compat.title(player, s.message("tier-title"), s.message("tier-subtitle", "tier", colored));
        }
        if (c.getBoolean("notifications.toast", true) && Compat.atLeast(1, 12, 0)) {
            try {
                if (toast == null) toast = new Toast(plugin);
                toast.show(player, tier);
            } catch (Throwable t) {
                plugin.getLogger().fine("Toast unavailable: " + t);
            }
        }
        Tier from = Tier.parse(c.getString("notifications.broadcast-from", "LT2"));
        if (c.getBoolean("notifications.broadcast", true) && from != null && tier.compareTo(from) >= 0) {
            Bukkit.broadcastMessage(s.prefixed("tier-broadcast", "player", player.getName(), "tier", colored));
        }
    }
}
