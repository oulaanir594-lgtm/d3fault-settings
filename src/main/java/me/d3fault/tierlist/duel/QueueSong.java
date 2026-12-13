package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.util.Compat;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Loops a note block melody for each waiting player. Only that player hears it. It ends by itself
 * when they stop waiting: arena found, queue left, or disconnect. The config is read once, and an
 * empty queue costs nothing.
 */
public final class QueueSong implements Runnable {
    private final TierPlugin plugin;
    private final Map<UUID, Integer> steps = new HashMap<>();
    private final boolean enabled;
    private final int[] notes;
    private final String modern, legacy;
    private final float volume;

    public QueueSong(TierPlugin plugin) {
        this.plugin = plugin;
        FileConfiguration c = plugin.getConfig();
        List<Integer> list = c.getIntegerList("queue-song.notes");
        notes = new int[list.size()];
        for (int i = 0; i < notes.length; i++) notes[i] = list.get(i);
        enabled = c.getBoolean("queue-song.enabled") && notes.length > 0;
        modern = c.getString("queue-song.sound.modern");
        legacy = c.getString("queue-song.sound.legacy");
        volume = (float) c.getDouble("queue-song.volume");
    }

    @Override
    public void run() {
        if (!enabled) return;
        if (!plugin.duels().hasWaiting()) {
            steps.clear();
            return;
        }
        List<UUID> waiting = plugin.duels().waiting();
        steps.keySet().retainAll(waiting);
        for (UUID id : waiting) {
            Player player = plugin.getServer().getPlayer(id);
            if (player == null) continue;
            int step = steps.containsKey(id) ? steps.get(id) : 0;
            steps.put(id, (step + 1) % notes.length);
            int note = notes[step % notes.length];
            // -1 is a rest. 0 to 24 are the note block pitches.
            if (note < 0 || note > 24) continue;
            plugin.sched().entity(player,
                    () -> Compat.sound(player, modern, legacy, volume, (float) Math.pow(2.0, (note - 12) / 12.0)));
        }
    }
}
