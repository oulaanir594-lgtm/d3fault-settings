package me.d3fault.tierlist.data;

import me.d3fault.tierlist.tier.Tier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class YamlStorage implements Storage {
    private final File file;
    private final Logger logger;

    public YamlStorage(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    @Override
    public synchronized Collection<PlayerData> load() {
        List<PlayerData> result = new ArrayList<>();
        if (!file.exists()) return result;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception e) {
            // Fail loudly: continuing would overwrite the damaged file with an empty one.
            throw new IllegalStateException("Cannot read " + file, e);
        }
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) return result;
        for (String key : players.getKeys(false)) {
            ConfigurationSection s = players.getConfigurationSection(key);
            Map<UUID, Long> recent = new HashMap<>();
            ConfigurationSection r = s.getConfigurationSection("recent");
            if (r != null) {
                for (String other : r.getKeys(false)) recent.put(UUID.fromString(other), r.getLong(other));
            }
            result.add(new PlayerData(UUID.fromString(key), s.getString("name", "?"), Tier.parse(s.getString("tier")),
                    s.getInt("kills"), s.getInt("wins"), s.getInt("losses"), recent));
        }
        return result;
    }

    @Override
    public synchronized void save(Collection<PlayerData> players) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (PlayerData live : players) {
            PlayerData p = live.copy();
            String path = "players." + p.id() + ".";
            yaml.set(path + "name", p.name());
            yaml.set(path + "tier", p.tier() == null ? null : p.tier().name());
            yaml.set(path + "kills", p.kills());
            yaml.set(path + "wins", p.wins());
            yaml.set(path + "losses", p.losses());
            for (Map.Entry<UUID, Long> e : p.recentWins().entrySet()) {
                yaml.set(path + "recent." + e.getKey(), e.getValue());
            }
        }
        try {
            File temp = new File(file.getPath() + ".tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save player data", e);
        }
    }
}
