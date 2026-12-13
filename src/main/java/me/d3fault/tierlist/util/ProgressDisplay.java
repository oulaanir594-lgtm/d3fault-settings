package me.d3fault.tierlist.util;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.tier.Tier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Progress toward the next tier. After a counted kill a bar shows the progress. When a tier is
 * reached the bar fills up to 100% and then shows COMPLETED. Uses a boss bar on 1.9+, and chat and
 * titles on older versions.
 */
public final class ProgressDisplay implements Listener {
    private static final int ANIMATION_STEPS = 10;

    private final TierPlugin plugin;
    private final BossDisplay boss;
    private final Map<UUID, ScheduledTask> animations = new java.util.concurrent.ConcurrentHashMap<>();

    public ProgressDisplay(TierPlugin plugin) {
        this.plugin = plugin;
        BossDisplay display = null;
        if (Compat.atLeast(1, 9, 0)) {
            try {
                display = new BossDisplay(plugin);
            } catch (Throwable t) {
                plugin.getLogger().fine("Boss bar unavailable: " + t);
            }
        }
        this.boss = display;
    }

    /** Fraction (0..1) of the current step toward the next tier. */
    public double fraction(PlayerData data) {
        Settings s = plugin.settings();
        Tier next = Tier.after(data.tier());
        if (next == null) return 1.0;
        int base = data.tier() == null ? 0 : s.kills(data.tier());
        int goal = s.kills(next);
        double value = (data.kills() - base) / (double) Math.max(1, goal - base);
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** Call after a counted kill: completes when the tier changed, otherwise shows progress. */
    public void afterKill(Player player, PlayerData data, Tier before, double previousFraction) {
        if (!plugin.settings().progressEnabled || player == null || !player.isOnline()) return;
        plugin.sched().entity(player, () -> {
            if (data.tier() != before) completed(player, data.tier(), previousFraction);
            else progress(player, data);
        });
    }

    public void progress(Player player, PlayerData data) {
        Settings s = plugin.settings();
        if (!s.progressEnabled || !s.killsMode) return;
        cancelAnimation(player.getUniqueId());
        Tier next = Tier.after(data.tier());
        double fraction = fraction(data);
        if (next == null) {
            render(player, s.message("progress-max", "tier", s.colored(data.tier())), 1.0, true, null);
            return;
        }
        int goal = s.kills(next);
        String text = s.message("progress-title", "tier", s.colored(data.tier()), "next", s.colored(next),
                "kills", data.kills(), "goal", goal, "percent", (int) Math.round(fraction * 100));
        String chat = s.message("progress-chat", "bar", textBar(fraction), "next", s.colored(next),
                "kills", data.kills(), "goal", goal);
        render(player, text, fraction, false, chat);
    }

    /** Fills the bar to 100%, then shows COMPLETED, then goes back to the next goal. */
    public void completed(Player player, Tier reached, double from) {
        Settings s = plugin.settings();
        if (!s.progressEnabled || reached == null) return;
        UUID id = player.getUniqueId();
        cancelAnimation(id);
        String done = s.message("progress-completed", "tier", s.colored(reached));
        if (boss == null) {
            // Old versions have no boss bar: one title instead of an animation.
            Compat.title(player, Text.color("&a&l\u2714 COMPLETED"), s.colored(reached));
            return;
        }
        double start = Math.max(0.0, Math.min(1.0, from));
        int[] step = {0};
        ScheduledTask task = plugin.sched().entityTimer(player, t -> {
            if (!player.isOnline()) {
                cancelAnimation(id);
                return;
            }
            step[0]++;
            double value = start + (1.0 - start) * step[0] / ANIMATION_STEPS;
            if (step[0] < ANIMATION_STEPS) {
                boss.show(player, s.message("progress-fill", "tier", s.colored(reached),
                        "percent", (int) Math.round(value * 100)), value, false, s.completeSeconds);
                return;
            }
            cancelAnimation(id);
            boss.show(player, done, 1.0, true, s.completeSeconds);
            plugin.sched().entityLater(player, () -> {
                if (player.isOnline() && !animations.containsKey(id)) progress(player, plugin.data().get(player));
            }, s.completeSeconds * 20L);
        }, 1L, 2L);
        if (task != null) animations.put(id, task);
    }

    private void render(Player player, String text, double fraction, boolean done, String chat) {
        Settings s = plugin.settings();
        if (boss != null) {
            boss.show(player, text, fraction, done, s.progressSeconds);
        } else if (chat != null) {
            player.sendMessage(s.message("prefix") + chat);
        } else {
            player.sendMessage(s.message("prefix") + text);
        }
    }

    /** Text bar such as the one in chat on old versions. */
    public String textBar(double fraction) {
        Settings s = plugin.settings();
        int filled = (int) Math.round(fraction * s.barLength);
        StringBuilder bar = new StringBuilder("\u00a7a");
        for (int i = 0; i < s.barLength; i++) {
            if (i == filled) bar.append("\u00a78");
            bar.append(i < filled ? s.barFilled : s.barEmpty);
        }
        return bar.toString();
    }

    private void cancelAnimation(UUID id) {
        ScheduledTask task = animations.remove(id);
        if (task != null) task.cancel();
    }

    public void clear(UUID id) {
        cancelAnimation(id);
        if (boss != null) boss.remove(id);
    }

    public void shutdown() {
        for (ScheduledTask task : animations.values()) task.cancel();
        animations.clear();
        if (boss != null) boss.clearAll();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { clear(e.getPlayer().getUniqueId()); }
}
