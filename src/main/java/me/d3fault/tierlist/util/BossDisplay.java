package me.d3fault.tierlist.util;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import java.util.Map;
import java.util.UUID;

/** Boss bar progress display. Only loaded on 1.9+, so older servers never touch the boss bar API. */
final class BossDisplay {
    private final TierPlugin plugin;
    private final Map<UUID, BossBar> bars = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTask> hides = new java.util.concurrent.ConcurrentHashMap<>();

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
        ScheduledTask old = hides.remove(id);
        if (old != null) old.cancel();
        ScheduledTask hide = plugin.sched().entityLater(player, () -> remove(id), seconds * 20L);
        if (hide != null) hides.put(id, hide);
    }

    void remove(UUID id) {
        ScheduledTask task = hides.remove(id);
        if (task != null) task.cancel();
        BossBar bar = bars.remove(id);
        if (bar != null) bar.removeAll();
    }

    void clearAll() {
        for (UUID id : new java.util.ArrayList<>(bars.keySet())) remove(id);
    }
}
