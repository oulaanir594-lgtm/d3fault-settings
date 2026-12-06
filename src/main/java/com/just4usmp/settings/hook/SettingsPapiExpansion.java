package com.just4usmp.settings.hook;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.model.ToggleState;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class SettingsPapiExpansion extends PlaceholderExpansion {

    private final Just4USettingsPlugin plugin;

    public SettingsPapiExpansion(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "just4usettings";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Just4U SMP";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null) {
            return "";
        }
        if (params.equalsIgnoreCase("mode")) {
            return plugin.dataStore().getMenuMode(offlinePlayer.getUniqueId(), plugin.settings().defaultMenuMode()).name();
        }
        Player player = offlinePlayer.getPlayer();
        if (player == null) {
            return "";
        }
        boolean formatted = params.endsWith("_status");
        String toggleId = formatted ? params.substring(0, params.length() - 7) : params;
        ToggleDefinition toggle = plugin.settings().toggles().get(toggleId);
        if (toggle == null) {
            return null;
        }
        ToggleState state = plugin.toggleService().getState(player, toggle);
        if (formatted) {
            return plugin.settings().statusLabel(state);
        }
        return switch (state) {
            case ON -> "true";
            case OFF -> "false";
            case UNKNOWN -> "unknown";
        };
    }
}
