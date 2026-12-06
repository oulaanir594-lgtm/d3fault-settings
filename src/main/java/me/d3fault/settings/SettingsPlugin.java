package me.d3fault.settings;

import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SettingsPlugin extends JavaPlugin {
    private static final String[] FILES = {"config.yml", "menu-settings.yml"};

    private volatile Cfg cfg;
    private volatile Map<String, Toggle> owned = new HashMap<>();
    private volatile boolean papi;
    private Toggles toggles;
    private Menus menus;

    @Override
    public void onEnable() {
        toggles = new Toggles(this);
        menus = new Menus(this);
        load();
        PluginCommand command = getCommand("settings");
        SettingsCommand executor = new SettingsCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(new Guard(this), this);
        getLogger().info("Loaded " + cfg.toggles.size() + " switches in " + cfg.categories.size() + " categories.");
    }

    @Override
    public void onDisable() {
        if (menus != null) menus.closeAll();
    }

    /** Reads both files again. Called on start and by /settings reload. */
    void reload() {
        menus.closeAll();
        load();
    }

    private void load() {
        for (String name : FILES) {
            File file = new File(getDataFolder(), name);
            if (!file.exists()) saveResource(name, false);
        }
        File configFile = new File(getDataFolder(), "config.yml");
        File menuFile = new File(getDataFolder(), "menu-settings.yml");
        FileConfiguration config = YamlConfiguration.loadConfiguration(configFile);
        FileConfiguration menu = YamlConfiguration.loadConfiguration(menuFile);
        writeBack(config, configFile, "config.yml", "toggles.");
        writeBack(menu, menuFile, "menu-settings.yml", "toggles.", "categories.");

        String language = config.getString("language", "EN").trim().toLowerCase(Locale.ROOT);
        File configLang = null, menuLang = null;
        if (!language.equals("en")) {
            configLang = language(language, "config.yml");
            menuLang = language(language, "menu-settings.yml");
        }
        Cfg fresh = new Cfg(Cfg.view(config, configLang), Cfg.view(menu, menuLang));
        cfg = fresh;
        papi = getServer().getPluginManager().isPluginEnabled("PlaceholderAPI");

        PluginManager pm = getServer().getPluginManager();
        Map<String, Toggle> commands = new HashMap<>();
        for (Toggle t : fresh.toggles.values()) {
            if (t.type == Toggle.Type.PERMISSION) {
                // An undeclared node is true for ops. Declaring it keeps every switch honest.
                if (pm.getPermission(t.permission) == null) {
                    pm.addPermission(new Permission(t.permission, PermissionDefault.FALSE));
                }
            } else if (t.console) {
                List<String> kept = new ArrayList<>();
                for (String token : t.command.toLowerCase(Locale.ROOT).split("\\s+")) {
                    if (!token.equals("%player%")) kept.add(token);
                }
                commands.put(String.join(" ", kept), t);
            }
            if (!fresh.toggleItems.containsKey(t.id)) {
                getLogger().warning("Switch '" + t.id + "' has no item in menu-settings.yml.");
            }
            if (fresh.categoryOf(t) == null) {
                getLogger().warning("Switch '" + t.id + "' (symbol " + t.symbol + ") is not in any category layout.");
            }
        }
        owned = commands;
        if (fresh.mainLayout.isEmpty()) getLogger().warning("main.layout in menu-settings.yml is empty.");
    }

    /** lang/<code>/<name>, copied from the jar the first time. Null when this language is not shipped. */
    private File language(String code, String name) {
        String path = "lang/" + code + "/" + name;
        File file = new File(getDataFolder(), path);
        if (!file.exists()) {
            if (getResource(path) == null) {
                getLogger().warning("Language '" + code + "' has no " + name + "; using English.");
                return null;
            }
            saveResource(path, false);
        }
        return file;
    }

    /**
     * Writes keys that are missing from the file back with their default, as config.yml promises.
     * Keys under the skipped prefixes are left alone so that deleting a switch or category sticks.
     */
    private void writeBack(FileConfiguration disk, File file, String resource, String... skip) {
        InputStreamReader reader = null;
        try {
            if (getResource(resource) == null) return;
            reader = new InputStreamReader(getResource(resource), StandardCharsets.UTF_8);
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(reader);
            boolean changed = false;
            for (String key : defaults.getKeys(true)) {
                if (defaults.isConfigurationSection(key) || disk.contains(key)) continue;
                boolean skipped = false;
                for (String prefix : skip) {
                    if (key.startsWith(prefix)) skipped = true;
                }
                if (skipped) continue;
                disk.set(key, defaults.get(key));
                changed = true;
            }
            if (changed) disk.save(file);
        } catch (IOException e) {
            getLogger().warning("Could not update " + resource + ": " + e.getMessage());
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
            }
        }
    }

    Cfg cfg() { return cfg; }

    Toggles toggles() { return toggles; }

    Menus menus() { return menus; }

    boolean papi() { return papi; }

    /** Typed command line (without the %player% word) to the console-backed switch that owns it. */
    Map<String, Toggle> owned() { return owned; }
}
