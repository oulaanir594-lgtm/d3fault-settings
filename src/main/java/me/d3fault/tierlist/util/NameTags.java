package me.d3fault.tierlist.util;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Map;
import java.util.UUID;

/** Tier prefixes in chat and the tab list. */
public final class NameTags implements Listener {
    private final TierPlugin plugin;
    /** Tab names this plugin has set, so unchanged names are not sent again. */
    private final Map<UUID, String> applied = new java.util.concurrent.ConcurrentHashMap<>();

    public NameTags(TierPlugin plugin) { this.plugin = plugin; }

    private String prefix(Player player) {
        PlayerData data = plugin.data().find(player.getUniqueId());
        return data == null ? "" : plugin.settings().prefix(data.tier());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        if (plugin.settings().chatPrefix) {
            e.setFormat(prefix(e.getPlayer()).replace("%", "%%") + e.getFormat());
        }
    }

    /** A rejoining player has a fresh tab name, so it must be applied again. */
    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        applied.remove(e.getPlayer().getUniqueId());
    }

    /** Only touches tab names this plugin has set, and only when they changed. */
    public void update() {
        boolean tab = plugin.settings().tabPrefix;
        if (!tab && applied.isEmpty()) return;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            plugin.sched().entity(player, () -> apply(player, tab));
        }
        applied.keySet().removeIf(id -> plugin.getServer().getPlayer(id) == null);
    }

    private void apply(Player player, boolean tab) {
        String prefix = tab ? prefix(player) : "";
        UUID id = player.getUniqueId();
        if (!prefix.isEmpty()) {
            String name = prefix + player.getName();
            if (!name.equals(applied.get(id))) {
                player.setPlayerListName(name);
                applied.put(id, name);
            }
        } else if (applied.remove(id) != null) {
            player.setPlayerListName(player.getName());
        }
    }
}
