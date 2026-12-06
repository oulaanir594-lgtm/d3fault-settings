package com.just4usmp.settings.storage;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.model.MenuMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class PlayerDataStore {

    private final Just4USettingsPlugin plugin;
    private final File file;
    private final Map<UUID, MenuMode> menuModes = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Boolean>> toggleStates = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    public PlayerDataStore(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "playerdata.yml");
    }

    public void load() {
        menuModes.clear();
        toggleStates.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(key);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            String modeRaw = players.getString(key + ".mode");
            if (modeRaw != null) {
                menuModes.put(uuid, MenuMode.parse(modeRaw, MenuMode.AUTO));
            }
            ConfigurationSection states = players.getConfigurationSection(key + ".toggles");
            if (states != null) {
                Map<String, Boolean> map = new ConcurrentHashMap<>();
                for (String toggleId : states.getKeys(false)) {
                    map.put(toggleId, states.getBoolean(toggleId));
                }
                toggleStates.put(uuid, map);
            }
        }
        dirty = false;
    }

    public MenuMode getMenuMode(UUID uuid, MenuMode fallback) {
        return menuModes.getOrDefault(uuid, fallback);
    }

    public void setMenuMode(UUID uuid, MenuMode mode) {
        menuModes.put(uuid, mode);
        dirty = true;
    }

    public Boolean getToggleState(UUID uuid, String toggleId) {
        Map<String, Boolean> map = toggleStates.get(uuid);
        return map == null ? null : map.get(toggleId);
    }

    public void setToggleState(UUID uuid, String toggleId, boolean value) {
        toggleStates.computeIfAbsent(uuid, ignored -> new ConcurrentHashMap<>()).put(toggleId, value);
        dirty = true;
    }

    public synchronized void saveIfDirty() {
        if (!dirty) {
            return;
        }
        saveNow();
    }

    public synchronized void saveNow() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data folder.");
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, MenuMode> entry : menuModes.entrySet()) {
            yaml.set("players." + entry.getKey() + ".mode", entry.getValue().name());
        }
        for (Map.Entry<UUID, Map<String, Boolean>> entry : toggleStates.entrySet()) {
            for (Map.Entry<String, Boolean> toggle : entry.getValue().entrySet()) {
                yaml.set("players." + entry.getKey() + ".toggles." + toggle.getKey(), toggle.getValue());
            }
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save playerdata.yml", e);
        }
    }
}
