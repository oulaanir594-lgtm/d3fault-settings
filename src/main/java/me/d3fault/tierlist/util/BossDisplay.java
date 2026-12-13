package me.d3fault.tierlist.util;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Boss bar progress display. Only loaded on 1.9+, so older servers never touch the boss bar API. */
final class BossDisplay {
    private final TierPlugin plugin;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Map<UUID, BukkitTask> hides = new HashMap<>();

    BossDisplay(TierPlugin plugin) { this.plugin = plugin; }

    void show(Player player, String title, double progress, boolean done, int seconds) {
        UUID id = player.getUniqueId();
        BossBar bar = bars.get(id);
        if (bar == null) {
            bar = Bukkit.createBossBar(title, BarColor.BLUE, BarStyle.SEGMENTED_20);
            bar.addPlayer(player);
            bars.put(id, bar);
        }
        bar.setTitle(title);
        bar.setColor(done ? BarColor.GREEN : BarColor.BLUE);
        bar.setStyle(done ? BarStyle.SOLID : BarStyle.SEGMENTED_20);
        bar.setProgress(Math.max(0.0, Math.min(1.0, progress)));
        bar.setVisible(true);
        BukkitTask old = hides.remove(id);
        if (old != null) old.cancel();
        hides.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> remove(id), seconds * 20L));
    }

    void remove(UUID id) {
        BukkitTask task = hides.remove(id);
        if (task != null) task.cancel();
        BossBar bar = bars.remove(id);
        if (bar != null) bar.removeAll();
    }

    void clearAll() {
        for (UUID id : new java.util.ArrayList<>(bars.keySet())) remove(id);
    }
}
