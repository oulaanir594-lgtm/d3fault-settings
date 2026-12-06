package com.just4usmp.settings;

import com.just4usmp.settings.command.SettingsCommand;
import com.just4usmp.settings.config.SettingsConfig;
import com.just4usmp.settings.hook.PlaceholderHook;
import com.just4usmp.settings.hook.SettingsPapiExpansion;
import com.just4usmp.settings.listener.CommandInterceptListener;
import com.just4usmp.settings.menu.MenuManager;
import com.just4usmp.settings.menu.dialog.DialogClickListener;
import com.just4usmp.settings.menu.dialog.DialogSupport;
import com.just4usmp.settings.menu.gui.GuiClickListener;
import com.just4usmp.settings.service.ToggleService;
import com.just4usmp.settings.storage.PlayerDataStore;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class Just4USettingsPlugin extends JavaPlugin {

    private SettingsConfig settingsConfig;
    private PlayerDataStore dataStore;
    private ToggleService toggleService;
    private MenuManager menuManager;
    private BukkitTask saveTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.settingsConfig = new SettingsConfig(getConfig());
        this.dataStore = new PlayerDataStore(this);
        this.dataStore.load();
        this.toggleService = new ToggleService(this);
        this.menuManager = new MenuManager(this);

        PluginCommand cmd = getCommand("settings");
        if (cmd != null) {
            SettingsCommand executor = new SettingsCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        Bukkit.getPluginManager().registerEvents(new GuiClickListener(this), this);
        Bukkit.getPluginManager().registerEvents(new CommandInterceptListener(this), this);

        if (DialogSupport.isAvailable()) {
            Bukkit.getPluginManager().registerEvents(new DialogClickListener(this), this);
            getLogger().info("Paper Dialog API detected - modern Dialog menus enabled.");
        } else {
            getLogger().info("Paper Dialog API not available - using Legacy Chest GUI mode.");
        }

        if (PlaceholderHook.isAvailable()) {
            new SettingsPapiExpansion(this).register();
            getLogger().info("Registered PlaceholderAPI expansion: %just4usettings_<toggle>%");
        }

        scheduleSaveTask();
        getLogger().info("Loaded " + settingsConfig.categories().size() + " categories and "
                + settingsConfig.toggles().size() + " toggles.");
    }

    @Override
    public void onDisable() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
        if (dataStore != null) {
            dataStore.saveNow();
        }
    }

    public void reloadSettings() {
        reloadConfig();
        this.settingsConfig = new SettingsConfig(getConfig());
        scheduleSaveTask();
    }

    private void scheduleSaveTask() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
        int interval = settingsConfig.saveIntervalSeconds();
        if (interval > 0) {
            long ticks = interval * 20L;
            this.saveTask = Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> dataStore.saveIfDirty(), ticks, ticks);
        }
    }

    public SettingsConfig settings() {
        return settingsConfig;
    }

    public PlayerDataStore dataStore() {
        return dataStore;
    }

    public ToggleService toggleService() {
        return toggleService;
    }

    public MenuManager menuManager() {
        return menuManager;
    }
}
