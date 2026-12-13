package me.d3fault.tierlist.data;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DataManager {
    private final TierPlugin plugin;
    private final Storage storage;
    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();

    public DataManager(TierPlugin plugin, Storage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public void load() {
        plugin.getDataFolder().mkdirs();
        for (PlayerData data : storage.load()) players.put(data.id(), data);
    }

    public void save() { storage.save(players.values()); }

    public Collection<PlayerData> all() { return players.values(); }

    public PlayerData find(UUID id) { return players.get(id); }

    public PlayerData find(String name) {
        for (PlayerData data : players.values()) {
            if (data.name().equalsIgnoreCase(name)) return data;
        }
        return null;
    }

    public PlayerData get(UUID id, String name) {
        PlayerData data = players.computeIfAbsent(id, key -> new PlayerData(key, name));
        data.setName(name);
        return data;
    }

    public PlayerData get(Player player) { return get(player.getUniqueId(), player.getName()); }
}
